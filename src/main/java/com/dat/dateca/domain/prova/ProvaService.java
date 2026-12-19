package com.dat.dateca.domain.prova;

import com.dat.dateca.shared.storage.FileStoragePort;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.friendship.FriendshipStatus;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ProvaService {
    @Autowired
    private com.dat.dateca.domain.turma.Convocacoes convocacoes;
    @Autowired
    private com.dat.dateca.domain.question.BancoEditorialService editorial;

    private static final long TAMANHO_MAXIMO_CAPA = 5 * 1024 * 1024;

    @Autowired
    private ProvaRepository provaRepository;

    @Autowired
    private ProvaSubmissaoRepository provaSubmissaoRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private FriendshipRepository friendshipRepository;

    @Autowired
    private FileStoragePort storage;

    @Autowired
    private ApplicationEventPublisher eventos;

    @Autowired
    private ProvaTentativaRepository tentativaRepository;

    @Autowired
    private Clock clock;

    public List<ProvaResumoDTO> listarMinhas(Student current) {
        if (current == null) {
            return List.of();
        }
        return provaRepository.findByCriadorIdOrderByCriadaEmDesc(current.getId()).stream()
                .map(prova -> new ProvaResumoDTO(prova, provaSubmissaoRepository.countByProva_Id(prova.getId())))
                .toList();
    }

    /**
     * Provas publicadas visíveis ao usuário. {@code current} é nulo para administradores e professores,
     * que não têm cadastro de aluno: eles veem as provas abertas a todos.
     */
    public List<ProvaResumoDTO> listarPublicas(Student current) {
        var recebidas = current == null ? java.util.Set.<UUID>of() : convocacoes.provas(current.getId());
        return provaRepository.publicasPara(current == null ? null : current.getId()).stream()
                .filter(prova -> prova.getVisibilidade() != VisibilidadeProva.TURMA || recebidas.contains(prova.getId()))
                .filter(prova -> current == null || !prova.getCriadorId().equals(current.getId()))
                .filter(prova -> prova.getVisibilidade() != VisibilidadeProva.AMIGOS
                        || (current != null && isFriend(prova.getCriadorId(), current.getId())))
                .map(prova -> new ProvaResumoDTO(prova, provaSubmissaoRepository.countByProva_Id(prova.getId())))
                .toList();
    }

    public ProvaDetalheDTO buscarDetalhe(UUID id, Student current) {
        Prova prova = getProvaOrThrow(id);
        checkEdicao(prova, current);
        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional(readOnly = true)
    public List<ProvaAdminResumoDTO> listarTodas() {
        List<Prova> provas = provaRepository.findAllByOrderByCriadaEmDesc();

        Set<UUID> criadorIds = provas.stream().map(Prova::getCriadorId).collect(Collectors.toSet());
        Map<UUID, String> nomesPorCriador = studentRepository.findAllById(criadorIds).stream()
                .collect(Collectors.toMap(Student::getId, Student::getName));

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
        String criadorNome = studentRepository.findById(prova.getCriadorId())
                .map(Student::getName)
                .orElseGet(() -> nomeAlternativo(prova));
        return new ProvaAdminDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id),
                tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(id), criadorNome);
    }

    @Transactional
    public ProvaDetalheDTO criar(ProvaForm form, Student current) {
        boolean publicar = deveSerPublicada(form);
        validarQuestoesParaPublicacao(form.questoes(), publicar);
        validarModoProva(form);

        Prova prova = new Prova(form, current.getId(), publicar);
        provaRepository.save(prova);
        if (publicar) {
            eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        }

        return new ProvaDetalheDTO(prova, 0);
    }

    @Transactional
    public ProvaDetalheDTO atualizar(UUID id, ProvaForm form, Student current) {
        Prova prova = bloquearParaAlteracao(id, current);

        boolean publicar = deveSerPublicada(form);
        validarQuestoesParaPublicacao(form.questoes(), publicar);
        validarModoProva(form);

        boolean jaPublicada = prova.isPublicada();
        prova.atualizar(form, publicar);
        provaRepository.save(prova);
        if (publicar && !jaPublicada) {
            eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        }

        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional
    public void excluir(UUID id, Student current) {
        Prova prova = bloquearParaAlteracao(id, current);
        provaRepository.delete(prova);
    }

    @Transactional
    public ProvaDetalheDTO publicar(UUID id, Student current) {
        Prova prova = getProvaOrThrow(id);
        checkEdicao(prova, current);

        if (prova.isPublicada()) {
            throw new ProvaConflitoException("Esta prova já está publicada");
        }

        if (prova.getQuestoes().isEmpty()) {
            throw new ProvaInvalidaException("Uma prova publicada precisa ter ao menos uma questão");
        }

        prova.publicar();
        provaRepository.save(prova);
        eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));

        return new ProvaDetalheDTO(prova, provaSubmissaoRepository.countByProva_Id(id));
    }

    @Transactional
    public ProvaCapaDTO salvarCapa(UUID id, MultipartFile file, Student current) throws IOException {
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

    /**
     * Abre a prova para o aluno. Numa prova sem duração, abrir já registra o início da tentativa. Numa prova
     * com duração, só devolve a capa: o tempo começa em {@link #iniciar}.
     */
    @Transactional(noRollbackFor = ProvaConflitoException.class) // o envio automático precisa ser gravado
    public ProvaAlunoDTO buscarParaAluno(UUID id, Student current) {
        if (current == null) {
            Prova prova = getProvaOrThrow(id);
            checkVisualizacao(prova, current);
            exigirAtiva(prova, "Esta prova não está disponível para respostas no momento");
            return new ProvaAlunoDTO(prova, storage);
        }
        Prova prova = provaRepository.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada: " + id));
        checkVisualizacao(prova, current);
        exigirSemSubmissao(prova, current);

        ProvaTentativa tentativa = tentativaRepository.findByProvaIdAndStudentId(id, current.getId()).orElse(null);
        if (tentativa == null) exigirVersaoAtual(prova);
        if (tentativa == null && prova.getDuracaoMinutos() != null) {
            exigirAtiva(prova, "Esta prova não está disponível para respostas no momento");
            return ProvaAlunoDTO.naoIniciada(prova);
        }
        return abrirTentativa(prova, tentativa, current);
    }

    /** Começa a contar o tempo. Idempotente: chamar de novo devolve a mesma tentativa, com o mesmo prazo. */
    @Transactional(noRollbackFor = ProvaConflitoException.class) // o envio automático precisa ser gravado
    public ProvaAlunoDTO iniciar(UUID id, Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem iniciar provas");
        }
        Prova prova = provaRepository.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada: " + id));
        checkVisualizacao(prova, current);
        exigirSemSubmissao(prova, current);
        ProvaTentativa tentativa = tentativaRepository.findByProvaIdAndStudentId(id, current.getId()).orElse(null);
        return abrirTentativa(prova, tentativa, current);
    }

    private ProvaAlunoDTO abrirTentativa(Prova prova, ProvaTentativa tentativa, Student current) {
        Instant agora = clock.instant();
        if (tentativa == null) {
            tentativa = novaTentativa(prova, current, agora);
        } else if (tentativa.prazoResposta().expirado(agora)) {
            finalizar(prova, tentativa, respostasValidasDoRascunho(prova, tentativa), true, agora);
            throw new ProvaConflitoException("O tempo acabou. As respostas salvas foram enviadas.");
        } else if (tentativa.getPrazo() == null) {
            exigirAtiva(prova, "Esta prova não está disponível para respostas no momento");
        }
        return new ProvaAlunoDTO(prova, storage, new ProvaTentativaDTO(tentativa, agora), current.getId());
    }

    private void exigirVersaoAtual(Prova prova) {
        if (prova.getProximaVersaoId() != null) {
            throw new ProvaConflitoException("Esta versão foi substituída. Abra a versão atual em Provas disponíveis.");
        }
    }

    private ProvaTentativa novaTentativa(Prova prova, Student current, Instant agora) {
        exigirVersaoAtual(prova);
        exigirAtiva(prova, "Esta prova não está disponível para respostas no momento");
        exigirVaga(prova);
        return tentativaRepository.save(new ProvaTentativa(prova, current.getId(), agora));
    }

    /** Salva as respostas marcadas até agora, para o envio automático quando o tempo acabar. */
    @Transactional
    public ProvaTentativaDTO salvarRascunho(UUID id, ProvaRascunhoForm form, Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem responder provas");
        }
        Prova prova = getProvaOrThrow(id);
        ProvaTentativa tentativa = tentativaRepository.findByProvaIdAndStudentId(id, current.getId())
                .orElseThrow(() -> new ProvaConflitoException("Inicie a prova antes de salvar respostas"));
        Instant agora = clock.instant();
        if (tentativa.isFinalizada() || !tentativa.prazoResposta().aceitaRespostas(agora)) {
            throw new ProvaConflitoException("O tempo desta prova acabou");
        }
        tentativa.salvarRascunho(lerRespostas(prova, form.respostas(), current.getId()), agora);
        return new ProvaTentativaDTO(tentativa, agora);
    }

    /**
     * Corrige e grava a prova. Depois do fim do tempo (com a tolerância), as respostas enviadas são ignoradas e
     * vale o rascunho salvo no servidor, como no envio automático.
     */
    @Transactional
    public ProvaResultadoDTO responder(UUID id, ProvaResponderForm form, Student current) {
        Prova prova = provaRepository.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada: " + id));
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem responder provas");
        }
        checkVisualizacao(prova, current);
        exigirSemSubmissao(prova, current);

        Instant agora = clock.instant();
        ProvaTentativa tentativa = tentativaRepository.findByProvaIdAndStudentId(id, current.getId()).orElse(null);
        if (tentativa == null) {
            if (prova.getDuracaoMinutos() != null) {
                throw new ProvaConflitoException("Inicie a prova antes de responder");
            }
            tentativa = novaTentativa(prova, current, agora);
        }

        if (tentativa.prazoResposta().expirado(agora)) {
            return finalizar(prova, tentativa, respostasValidasDoRascunho(prova, tentativa), true, agora);
        }
        if (tentativa.getPrazo() == null) {
            exigirAtiva(prova, "Esta prova não está ativa para respostas no momento");
        }
        return finalizar(prova, tentativa, lerRespostas(prova, form.respostas(), current.getId()), false, agora);
    }

    /** Resultado da prova já respondida pelo aluno. No modo prova, o gabarito só vem depois do encerramento. */
    @Transactional
    public ProvaResultadoDTO resultado(UUID id, Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos têm resultado de prova");
        }
        Prova prova = getProvaOrThrow(id);
        ProvaTentativa tentativa = tentativaRepository.findByProvaIdAndStudentId(id, current.getId()).orElse(null);
        if (tentativa != null && !tentativa.isFinalizada()) {
            finalizarSeVencida(tentativa.getId());
        }
        ProvaSubmissao submissao = provaSubmissaoRepository.findByProva_IdAndStudentId(id, current.getId())
                .orElseThrow(() -> new EntityNotFoundException("Você ainda não respondeu esta prova"));
        boolean automatico = tentativa != null && tentativa.isEnvioAutomatico();
        return comComentarios(ProvaResultadoDTO.de(prova, submissao, automatico, clock));
    }

    /**
     * Envia com o rascunho uma tentativa cujo tempo acabou. Seguro com várias instâncias: a prova fica travada e a
     * existência da submissão é conferida depois da trava.
     *
     * @return se a tentativa foi enviada agora
     */
    @Transactional
    public boolean finalizarSeVencida(UUID tentativaId) {
        ProvaTentativa tentativa = tentativaRepository.findById(tentativaId).orElse(null);
        if (tentativa == null || tentativa.isFinalizada()) {
            return false;
        }
        Prova prova = provaRepository.findLockedById(tentativa.getProvaId()).orElse(null);
        if (prova == null) {
            tentativaRepository.delete(tentativa);
            return false;
        }
        Instant agora = clock.instant();
        if (!tentativa.prazoResposta().expirado(agora)
                || provaSubmissaoRepository.existsByProva_IdAndStudentId(prova.getId(), tentativa.getStudentId())) {
            return false;
        }
        finalizar(prova, tentativa, respostasValidasDoRascunho(prova, tentativa), true, agora);
        return true;
    }

    private ProvaResultadoDTO finalizar(Prova prova, ProvaTentativa tentativa, Map<UUID, Character> respostas,
                                        boolean automatico, Instant agora) {
        List<ProvaResposta> respostasSalvas = new ArrayList<>();
        int acertos = 0;
        for (ProvaQuestao questao : prova.getQuestoes()) {
            Character escolhida = OrdemAlternativas.de(questao, tentativa.getStudentId()).original(respostas.get(questao.getId()));
            if (questao.acertou(escolhida)) {
                acertos++;
            }
            if (escolhida != null) {
                respostasSalvas.add(new ProvaResposta(questao.getId(), escolhida));
            }
        }

        int pontuacao = acertos * prova.getDificuldade().getKey();
        ProvaSubmissao submissao = new ProvaSubmissao(prova, tentativa.getStudentId(), respostasSalvas, pontuacao, acertos);
        provaSubmissaoRepository.save(submissao);
        tentativa.finalizar(agora, automatico);
        eventos.publishEvent(new ProvaRespondidaEvent(submissao.getId(), prova.getId(), tentativa.getStudentId()));

        return comComentarios(ProvaResultadoDTO.de(prova, submissao, automatico, clock));
    }

    /** Valida as respostas enviadas: questões da versão atual da prova e alternativas existentes. */
    private Map<UUID, Character> lerRespostas(Prova prova, List<ProvaRespostaForm> respostas, UUID aluno) {
        Map<UUID, ProvaQuestao> questoes = new HashMap<>();
        prova.getQuestoes().forEach(q -> questoes.put(q.getId(), q));

        Map<UUID, Character> respostasPorQuestao = new HashMap<>();
        for (ProvaRespostaForm resposta : respostas) {
            if (respostasPorQuestao.put(resposta.provaQuestaoId(), resposta.respostaEscolhida()) != null) {
                throw new ProvaInvalidaException("Questão repetida nas respostas");
            }
            ProvaQuestao questao = questoes.get(resposta.provaQuestaoId());
            if (questao == null) {
                throw new ProvaConflitoException("A prova foi atualizada. Reabra a prova antes de responder.");
            }
            Character original = OrdemAlternativas.de(questao, aluno).original(resposta.respostaEscolhida());
            if (original == null || !questao.possuiAlternativa(original)) {
                throw new ProvaInvalidaException("Selecione uma alternativa válida para cada questão");
            }
        }
        return respostasPorQuestao;
    }

    /** O rascunho já foi validado ao salvar; descarta só o que a edição da prova tornou inválido. */
    private Map<UUID, Character> respostasValidasDoRascunho(Prova prova, ProvaTentativa tentativa) {
        Map<UUID, Character> rascunho = tentativa.rascunhoPorQuestao();
        Map<UUID, Character> validas = new HashMap<>();
        for (ProvaQuestao questao : prova.getQuestoes()) {
            Character letra = rascunho.get(questao.getId());
            Character original = OrdemAlternativas.de(questao, tentativa.getStudentId()).original(letra);
            if (original != null && questao.possuiAlternativa(original)) {
                validas.put(questao.getId(), letra);
            }
        }
        return validas;
    }

    private void exigirAtiva(Prova prova, String mensagem) {
        if (!"Ativo".equals(prova.getStatusCalculado(clock))) {
            throw new ProvaConflitoException(mensagem);
        }
    }

    private void exigirSemSubmissao(Prova prova, Student current) {
        if (provaSubmissaoRepository.existsByProva_IdAndStudentId(prova.getId(), current.getId())) {
            throw new ProvaConflitoException("Você já respondeu esta prova");
        }
    }

    /** Uma tentativa em andamento já reserva a vaga. */
    private void exigirVaga(Prova prova) {
        if (prova.getMaxParticipantes() == null) {
            return;
        }
        long ocupadas = provaSubmissaoRepository.countByProva_Id(prova.getId())
                + tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(prova.getId());
        if (ocupadas >= prova.getMaxParticipantes()) {
            throw new ProvaConflitoException("O limite de participantes desta prova foi atingido");
        }
    }

    public List<ProvaRankingDTO> ranking(UUID id, Student current) {
        Prova prova = getProvaOrThrow(id);
        checkVisualizacao(prova, current);

        if (!prova.isRankingDisponivel()) {
            throw new ProvaConflitoException("O ranking desta prova ainda não está disponível");
        }

        List<ProvaSubmissao> submissoes = provaSubmissaoRepository.findByProva_IdOrderByAcertosDescRespondidoEmAsc(id);

        Set<UUID> studentIds = submissoes.stream().map(ProvaSubmissao::getStudentId).collect(Collectors.toSet());
        Map<UUID, Student> students = studentRepository.findAllById(studentIds).stream()
                .collect(Collectors.toMap(Student::getId, s -> s));

        List<ProvaRankingDTO> resultado = new ArrayList<>();
        int posicao = 1;
        for (ProvaSubmissao submissao : submissoes) {
            Student student = students.get(submissao.getStudentId());
            resultado.add(new ProvaRankingDTO(
                    posicao++,
                    submissao.getStudentId(),
                    student != null ? student.getName() : "Desconhecido",
                    submissao.getPontuacao(),
                    submissao.getAcertos(),
                    submissao.getRespondidoEm()
            ));
        }

        return resultado;
    }

    @Transactional(readOnly = true)
    public List<ProvaRankingDTO> rankingAdmin(UUID id) {
        getProvaOrThrow(id);

        List<ProvaSubmissao> submissoes =
                provaSubmissaoRepository.findByProva_IdOrderByAcertosDescRespondidoEmAsc(id);

        Set<UUID> studentIds = submissoes.stream().map(ProvaSubmissao::getStudentId).collect(Collectors.toSet());
        Map<UUID, Student> students = studentRepository.findAllById(studentIds).stream()
                .collect(Collectors.toMap(Student::getId, s -> s));

        List<ProvaRankingDTO> resultado = new ArrayList<>();
        int posicao = 1;
        for (ProvaSubmissao submissao : submissoes) {
            Student student = students.get(submissao.getStudentId());
            resultado.add(new ProvaRankingDTO(
                    posicao++,
                    submissao.getStudentId(),
                    student != null ? student.getName() : "Desconhecido",
                    submissao.getPontuacao(),
                    submissao.getAcertos(),
                    submissao.getRespondidoEm()
            ));
        }

        return resultado;
    }

    @Transactional(readOnly = true)
    public ProvaAlunoDTO impressao(UUID id, User usuario) {
        return new ProvaAlunoDTO(provaDoPainel(id, usuario), storage);
    }

    private Prova provaDoPainel(UUID id, User usuario) {
        Prova prova = getProvaOrThrow(id);
        if (usuario.getRoles() != RoleEnum.ADMIN && (usuario.getRoles() != RoleEnum.PROFESSOR
                || !usuario.getId().equals(prova.getUsuarioImportadorId()))) {
            throw new ProvaAccessDeniedException();
        }
        return prova;
    }

    @Transactional(readOnly = true)
    public ProvaRelatorioDTO relatorio(UUID id, User usuario) {
        Prova prova = provaDoPainel(id, usuario);
        return ProvaRelatorioCalculator.calcular(
                id, prova.getQuestoes(), provaSubmissaoRepository.findWithRespostasByProva_Id(id));
    }

    private String nomeAlternativo(Prova prova) {
        return prova.getUsuarioImportadorId() != null ? "Equipe DATECA" : "Desconhecido";
    }

    private boolean isFriend(UUID a, UUID b) {
        return friendshipRepository.findBetween(a, b)
                .map(f -> f.getStatus() == FriendshipStatus.ACCEPTED)
                .orElse(false);
    }

    private void checkVisualizacao(Prova prova, Student current) {
        UUID currentId = current != null ? current.getId() : null;

        if (prova.getCriadorId().equals(currentId)) {
            return;
        }

        if (!prova.isPublicada()) {
            throw new ProvaAccessDeniedException();
        }

        if (prova.getVisibilidade() == VisibilidadeProva.TURMA && !convocacoes.provas(currentId).contains(prova.getId())) {
            throw new ProvaAccessDeniedException();
        }
        if (prova.getVisibilidade() == VisibilidadeProva.AMIGOS
                && (currentId == null || !isFriend(prova.getCriadorId(), currentId))) {
            throw new ProvaAccessDeniedException();
        }
    }

    private Prova bloquearParaAlteracao(UUID id, Student current) {
        Prova prova = provaRepository.findLockedById(id)
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada"));
        checkEdicao(prova, current);
        if (prova.importadaComOrigem()) {
            throw new ProvaConflitoException("Edite provas importadas pelo editor de versões.");
        }
        if (tentativaRepository.countByProvaIdAndFinalizadaEmIsNull(id) > 0
                || provaSubmissaoRepository.countByProva_Id(id) > 0) {
            throw new ProvaConflitoException("Um aluno já iniciou a prova. A edição e a exclusão estão bloqueadas.");
        }
        return prova;
    }

    private void checkEdicao(Prova prova, Student current) {
        if (current == null || !prova.getCriadorId().equals(current.getId())) {
            throw new ProvaAccessDeniedException();
        }
    }

    /** Sem data de encerramento, o gabarito do modo prova nunca seria liberado. */
    private void validarModoProva(ProvaForm form) {
        if (form.visibilidade() == VisibilidadeProva.TURMA) throw new ProvaAccessDeniedException();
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

    private ProvaResultadoDTO comComentarios(ProvaResultadoDTO resultado) {
        if (!resultado.gabaritoDisponivel()) return resultado;
        var textos = editorial.comentarios(resultado.gabarito().stream().map(i -> i.provaQuestaoId().toString()).toList());
        if (textos.isEmpty()) return resultado;
        var itens = resultado.gabarito().stream().map(i -> {
            String texto = textos.get(i.provaQuestaoId().toString());
            if (texto == null) return i;
            if (i.comment() != null && !i.comment().isBlank()) texto = i.comment() + "\n\n" + texto;
            return new ProvaResultadoItemDTO(i.provaQuestaoId(), i.correctAnswer(), i.respostaEscolhida(), i.correta(), texto);
        }).toList();
        return new ProvaResultadoDTO(resultado.pontuacao(), resultado.totalQuestoes(), resultado.acertos(), itens,
                true, resultado.gabaritoLiberadoEm(), resultado.envioAutomatico());
    }
}
