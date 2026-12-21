package com.dat.dateca.domain.prova;

import com.dat.dateca.shared.storage.FileStoragePort;
import com.dat.dateca.academico.contracts.ConvocacoesDoAluno;
import com.dat.dateca.social.contracts.Amizades;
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
    private StudentRepository studentRepository;

    @Autowired
    private Amizades amizades;

    @Autowired
    private FileStoragePort storage;

    @Autowired
    private ApplicationEventPublisher eventos;

    @Autowired
    private ProvaTentativaRepository tentativaRepository;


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
                        || (current != null && amizades.amigos(prova.getCriadorId(), current.getId())))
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

    private void checkVisualizacao(Prova prova, Student current) {
        UUID aluno = current != null ? current.getId() : null;
        prova.exigirVisivelPara(aluno, () -> convocacoes.provas(aluno).contains(prova.getId()),
                () -> amizades.amigos(prova.getCriadorId(), aluno));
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
}
