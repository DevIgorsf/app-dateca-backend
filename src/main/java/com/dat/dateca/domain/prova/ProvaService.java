package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.storage.FileStoragePort;
import com.dat.dateca.academico.contracts.PerfilAluno;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.social.contracts.Amizades;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProvaService {
    @Autowired
    private ConvocacoesDoAluno convocacoes;

    private static final long TAMANHO_MAXIMO_CAPA = 5 * 1024 * 1024;

    @Autowired
    private ProvaRepository provaRepository;

    @Autowired
    private ProvaSubmissaoRepository provaSubmissaoRepository;

    @Autowired
    private PerfisDeAlunos alunos;

    @Autowired
    private Amizades amizades;

    @Autowired
    private SegmentosDoBanco segmentos;

    @Autowired
    private FileStoragePort storage;

    @Autowired
    private ApplicationEventPublisher eventos;

    @Autowired
    private ProvaTentativaRepository tentativaRepository;

    @Autowired
    private com.dat.dateca.domain.simulado.BancoDeTreino bancoDeTreino;

    @Autowired
    private ProvaQuestaoRepository provaQuestoes;

    @Autowired
    private CorrecoesPublicadas correcoes;

    @Autowired
    private com.dat.dateca.questoes.contracts.Classificacoes classificacoes;

    @Autowired
    private java.time.Clock clock;

    private QuestoesDoBancoNaProva banco() {
        return new QuestoesDoBancoNaProva(bancoDeTreino, segmentos, provaQuestoes, correcoes, classificacoes, clock);
    }


    public List<ProvaResumoDTO> listarMinhas(UUID current) {
        if (current == null) {
            return List.of();
        }
        return provaRepository.findByCriadorIdOrderByCriadaEmDesc(current).stream()
                .map(prova -> new ProvaResumoDTO(prova, provaSubmissaoRepository.countByProva_Id(prova.getId())))
                .toList();
    }

    /**
     * Provas publicadas visíveis ao usuário. {@code current} é nulo para administradores e professores,
     * que não têm cadastro de aluno: eles veem as provas abertas a todos.
     */
    public List<ProvaResumoDTO> listarPublicas(UUID current) {
        var recebidas = current == null ? java.util.Set.<UUID>of() : convocacoes.provas(current);
        return provaRepository.publicasPara(current, segmentos.liberados()).stream()
                .filter(prova -> prova.getVisibilidade() != VisibilidadeProva.TURMA || recebidas.contains(prova.getId()))
                .filter(prova -> !prova.isRetirada())
                .filter(prova -> current == null || !prova.getCriadorId().equals(current))
                .filter(prova -> prova.getVisibilidade() != VisibilidadeProva.AMIGOS
                        || (current != null && amizades.amigos(prova.getCriadorId(), current)))
                .map(prova -> new ProvaResumoDTO(prova, provaSubmissaoRepository.countByProva_Id(prova.getId())))
                .toList();
    }

    public ProvaDetalheDTO buscarDetalhe(UUID id, UUID current) {
        Prova prova = getProvaOrThrow(id);
        checkEdicao(prova, current);
        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional(readOnly = true)
    public List<ProvaAdminResumoDTO> listarTodas() {
        List<Prova> provas = provaRepository.findAllByOrderByCriadaEmDesc();

        Set<UUID> criadorIds = provas.stream().map(Prova::getCriadorId).collect(Collectors.toSet());
        Map<UUID, String> nomesPorCriador = alunos.nomes(criadorIds);

        return provas.stream()
                .map(prova -> new ProvaAdminResumoDTO(
                        prova,
                        provaSubmissaoRepository.countByProva_Id(prova.getId()),
                        tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(prova.getId()),
                        nomesPorCriador.getOrDefault(prova.getCriadorId(), nomeAlternativo(prova))))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProvaAdminDetalheDTO buscarDetalheAdmin(UUID id) {
        Prova prova = getProvaOrThrow(id);
        String criadorNome = alunos.perfil(prova.getCriadorId())
                .map(PerfilAluno::nome)
                .orElseGet(() -> nomeAlternativo(prova));
        return new ProvaAdminDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id),
                tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(id), criadorNome);
    }

    @Transactional
    public ProvaDetalheDTO criar(ProvaForm form, UUID current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos criam provas por aqui");
        }
        boolean publicar = deveSerPublicada(form);
        validarQuestoesParaPublicacao(form.questoes(), publicar);
        validarModoProva(form);

        Prova prova = new Prova(comQuestoesDoBanco(form, current), current, publicar);
        gravar(prova);
        if (publicar) {
            eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        }

        return new ProvaDetalheDTO(prova, 0);
    }

    /**
     * Grava e publica o desafio rápido, com as questões do banco já sorteadas por quem chama. O autor também responde.
     */
    @Transactional
    public UUID criarSorteada(ProvaForm form, UUID current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos criam desafios");
        }
        validarQuestoesParaPublicacao(form.questoes(), true);
        validarModoProva(form);
        Prova prova = new Prova(comQuestoesDoBanco(form, current), current, true);
        prova.marcarSorteada();
        gravar(prova);
        eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        return prova.getId();
    }

    @Transactional
    public ProvaDetalheDTO atualizar(UUID id, ProvaForm form, UUID current) {
        Prova prova = bloquearParaAlteracao(id, current);

        boolean publicar = deveSerPublicada(form);
        validarQuestoesParaPublicacao(form.questoes(), publicar);
        validarModoProva(form);

        boolean jaPublicada = prova.isPublicada();
        prova.atualizar(comQuestoesDoBanco(form, current), publicar);
        gravar(prova);
        if (publicar && !jaPublicada) {
            eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        }

        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional
    public void excluir(UUID id, UUID current) {
        Prova prova = bloquearParaAlteracao(id, current, true);
        provaRepository.delete(prova);
    }

    @Transactional
    public ProvaDetalheDTO publicar(UUID id, UUID current) {
        Prova prova = getProvaOrThrow(id);
        checkEdicao(prova, current);

        if (prova.isPublicada()) {
            throw new ProvaConflitoException("Esta prova já está publicada");
        }

        if (prova.getQuestoes().isEmpty()) {
            throw new ProvaInvalidaException("Uma prova publicada precisa ter ao menos uma questão");
        }

        if (prova.isRetirada()) {
            throw new ProvaConflitoException("Esta prova foi retirada pela administração.");
        }
        prova.publicar();
        prova.exigirRegrasDoDesafio();
        provaRepository.save(prova);
        eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));

        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional
    public ProvaCapaDTO salvarCapa(UUID id, MultipartFile file, UUID current) throws IOException {
        Prova prova = getProvaOrThrow(id);
        checkEdicao(prova, current);

        String contentType = file.getContentType();
        if (contentType == null || !(contentType.equals("image/png") || contentType.equals("image/jpeg"))) {
            throw new ProvaInvalidaException("A capa deve ser uma imagem PNG ou JPG");
        }

        if (file.getSize() > TAMANHO_MAXIMO_CAPA) {
            throw new ProvaInvalidaException("A capa deve ter no máximo 5MB");
        }

        String base64 = Base64.getEncoder().encodeToString(file.getBytes());
        String capaUrl = "data:" + contentType + ";base64," + base64;

        prova.definirCapa(capaUrl);
        provaRepository.save(prova);

        return new ProvaCapaDTO(capaUrl);
    }

    public List<ProvaRankingDTO> ranking(UUID id, UUID current) {
        Prova prova = getProvaOrThrow(id);
        checkVisualizacao(prova, current);

        if (!prova.isRankingDisponivel()) {
            throw new ProvaConflitoException("O ranking desta prova ainda não está disponível");
        }

        List<ProvaSubmissao> submissoes = provaSubmissaoRepository.findByProva_IdOrderByAcertosDescRespondidoEmAsc(id);
        // Quem saiu do ranking não aparece para os outros alunos. O painel (rankingAdmin) continua vendo todos.
        var ocultos = alunos.ocultosNoRanking(submissoes.stream().map(ProvaSubmissao::getStudentId).toList());
        ocultos.remove(current);

        return ranking(submissoes.stream().filter(s -> !ocultos.contains(s.getStudentId())).toList());
    }

    @Transactional(readOnly = true)
    public List<ProvaRankingDTO> rankingAdmin(UUID id) {
        getProvaOrThrow(id);

        List<ProvaSubmissao> submissoes =
                provaSubmissaoRepository.findByProva_IdOrderByAcertosDescRespondidoEmAsc(id);

        return ranking(submissoes);
    }

    private List<ProvaRankingDTO> ranking(List<ProvaSubmissao> submissoes) {
        var nomes = alunos.nomes(submissoes.stream().map(ProvaSubmissao::getStudentId).collect(Collectors.toSet()));
        List<ProvaRankingDTO> resultado = new ArrayList<>();
        for (ProvaSubmissao submissao : submissoes) {
            resultado.add(new ProvaRankingDTO(
                    resultado.size() + 1,
                    submissao.getStudentId(),
                    nomes.getOrDefault(submissao.getStudentId(), "Desconhecido"),
                    submissao.getPontuacao(),
                    submissao.getAcertos(),
                    submissao.getRespondidoEm()
            ));
        }
        return resultado;
    }

    @Transactional(readOnly = true)
    public ProvaAlunoDTO impressao(UUID id, ContaAutenticada usuario) {
        return new ProvaAlunoDTO(provaDoPainel(id, usuario), storage);
    }

    private Prova provaDoPainel(UUID id, ContaAutenticada usuario) {
        Prova prova = getProvaOrThrow(id);
        if (usuario.papel() != Papel.ADMIN && (usuario.papel() != Papel.PROFESSOR
                || !Long.valueOf(usuario.contaId()).equals(prova.getUsuarioImportadorId()))) {
            throw new ProvaAccessDeniedException();
        }
        return prova;
    }

    @Transactional(readOnly = true)
    public ProvaRelatorioDTO relatorio(UUID id, ContaAutenticada usuario) {
        Prova prova = provaDoPainel(id, usuario);
        return ProvaRelatorioCalculator.calcular(
                id, prova.getQuestoes(), provaSubmissaoRepository.findWithRespostasByProva_Id(id));
    }

    private String nomeAlternativo(Prova prova) {
        return prova.getUsuarioImportadorId() != null ? "Equipe DATECA" : "Desconhecido";
    }

    private void checkVisualizacao(Prova prova, UUID aluno) {
        prova.exigirVisivelPara(aluno, () -> convocacoes.provas(aluno).contains(prova.getId()),
                () -> amizades.amigos(prova.getCriadorId(), aluno));
    }

    private Prova bloquearParaAlteracao(UUID id, UUID current) {
        return bloquearParaAlteracao(id, current, false);
    }

    private Prova bloquearParaAlteracao(UUID id, UUID current, boolean excluir) {
        Prova prova = provaRepository.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada"));
        checkEdicao(prova, current);
        if (prova.importadaComOrigem()) {
            throw new ProvaConflitoException("Edite provas importadas pelo editor de versões.");
        }
        if (prova.isRetirada() && !excluir) {
            throw new ProvaConflitoException("Esta prova foi retirada pela administração. Você ainda pode excluí-la.");
        }
        if (tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(id) > 0
                || provaSubmissaoRepository.countByProva_Id(id) > 0) {
            throw new ProvaConflitoException("Um aluno já iniciou a prova. A edição e a exclusão estão bloqueadas.");
        }
        return prova;
    }

    private void checkEdicao(Prova prova, UUID current) {
        if (current == null || !prova.getCriadorId().equals(current)) {
            throw new ProvaAccessDeniedException();
        }
    }

    /** Troca as questões do banco pelo conteúdo atual, que o aluno não informa. */
    private ProvaForm comQuestoesDoBanco(ProvaForm form, UUID autor) {
        var questoes = banco().preencher(form.questoes(), autor);
        return new ProvaForm(form.titulo(), form.descricao(), form.disciplina(), form.dificuldade(), form.capaUrl(),
                questoes, form.dataAbertura(), form.horaAbertura(), form.dataEncerramento(), form.maxParticipantes(),
                form.visibilidade(), form.status(), form.duracaoMinutos(), form.gabaritoAoFinal());
    }

    private void gravar(Prova prova) {
        var banco = banco();
        banco.vincular(prova);
        prova.exigirRegrasDoDesafio();
        provaRepository.saveAndFlush(prova);
        banco.classificar(prova);
    }

    /** Sem data de encerramento, o gabarito do modo prova nunca seria liberado. */
    private void validarModoProva(ProvaForm form) {
        if (form.visibilidade() == VisibilidadeProva.TURMA) throw new ProvaAccessDeniedException();
        if (form.visibilidade() == VisibilidadeProva.GRUPO) {
            throw new ProvaInvalidaException("Escolha entre Somente amigos e Desafio público.");
        }
        if (Boolean.TRUE.equals(form.gabaritoAoFinal()) && form.dataEncerramento() == null) {
            throw new ProvaInvalidaException("O modo prova precisa de uma data de encerramento");
        }
    }

    private boolean deveSerPublicada(ProvaForm form) {
        return form.status() == null || !"Rascunho".equalsIgnoreCase(form.status());
    }

    private void validarQuestoesParaPublicacao(List<ProvaQuestaoForm> questoes, boolean publicar) {
        if (publicar && (questoes == null || questoes.isEmpty())) {
            throw new ProvaInvalidaException("Uma prova publicada precisa ter ao menos uma questão");
        }
    }

    private Prova getProvaOrThrow(UUID id) {
        return provaRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada: " + id));
    }
}
