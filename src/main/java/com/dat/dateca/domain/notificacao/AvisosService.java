package com.dat.dateca.domain.notificacao;

import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.domain.desempenho.ContagemAluno;
import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.friendship.FriendshipStatus;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Decide quem recebe cada aviso e com que texto. Chamado pelo {@link NotificacaoListener}, que abre uma transação
 * nova depois do commit de quem publicou o evento, e pelo {@link ProvaAberturaJob}.
 */
@Service
@RequiredArgsConstructor
public class AvisosService {

    /** Só avisa sobre provas que abriram há pouco, para não avisar de provas antigas no primeiro deploy. */
    static final Duration JANELA_ABERTURA = Duration.ofHours(1);

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final Notificacoes notificacoes;
    private final com.dat.dateca.domain.turma.Convocacoes convocacoes;
    private final ProvaRepository provas;
    private final ProvaSubmissaoRepository submissoes;
    private final FriendshipRepository amizades;
    private final StudentRepository alunos;
    private final DesempenhoQuestaoRepository desempenho;
    private final EntityManager entityManager;
    private final Clock clock;

    /** Prova aberta agora: "nova prova"; agendada: "abre em". Encerrada não gera aviso. */
    @Transactional
    public int avisarPublicacao(UUID provaId) {
        Optional<Prova> encontrada = provas.findById(provaId).filter(Prova::isPublicada);
        if (encontrada.isEmpty()) {
            return 0;
        }
        Prova prova = encontrada.get();
        return switch (prova.getStatusCalculado(clock)) {
            case "Ativo" -> enviarAoPublico(prova, aberta(prova, TipoNotificacao.PROVA_PUBLICADA, "Nova prova disponível"));
            case "Agendado" -> enviarAoPublico(prova, new NovaNotificacao(TipoNotificacao.PROVA_AGENDADA,
                    "Prova agendada", prova.getTitulo() + " abre " + quandoAbre(prova) + ".",
                    linkResponder(prova), "AGENDADA:" + prova.getId()));
            default -> 0;
        };
    }

    /** Provas que abriram dentro da janela e ainda não foram avisadas. */
    @Transactional(readOnly = true)
    public List<UUID> provasRecemAbertas() {
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.now(clock);
        return provas.findByPublicadaTrueAndDataAberturaBetween(hoje.minusDays(1), hoje).stream()
                .filter(p -> p.getProximaVersaoId() == null)
                .filter(p -> {
                    Instant abertura = abertura(p);
                    return !abertura.isAfter(agora) && abertura.isAfter(agora.minus(JANELA_ABERTURA));
                })
                .filter(p -> "Ativo".equals(p.getStatusCalculado(clock)))
                .map(Prova::getId)
                .toList();
    }

    /**
     * Avisa a abertura de uma prova agendada. A instância que consegue gravar a linha em
     * {@code prova_abertura_notificada} é a única que envia; nas outras, o {@code INSERT IGNORE} grava zero linhas.
     *
     * @return quantas notificações foram gravadas; 0 se outra instância já tinha avisado
     */
    @Transactional
    public int avisarAbertura(UUID provaId) {
        int reivindicada = entityManager.createNativeQuery(
                        "INSERT IGNORE INTO prova_abertura_notificada (prova_id, notificada_em) VALUES (?1, ?2)")
                .setParameter(1, provaId)
                .setParameter(2, clock.instant())
                .executeUpdate();
        if (reivindicada == 0) {
            return 0;
        }
        return provas.findById(provaId)
                .map(prova -> enviarAoPublico(prova, aberta(prova, TipoNotificacao.PROVA_INICIADA, "Prova aberta")))
                .orElse(0);
    }

    /**
     * Avisa os amigos que fizeram menos pontos na prova. No modo prova, enquanto o ranking não é liberado, ninguém é
     * avisado: o aviso revelaria a pontuação antes da hora.
     */
    @Transactional
    public int avisarSuperacaoNaProva(UUID provaId, UUID alunoId) {
        Prova prova = provas.findById(provaId).orElse(null);
        if (prova == null || !prova.isRankingDisponivel()) {
            return 0;
        }
        List<ProvaSubmissao> todas = submissoes.findByProva_IdOrderByAcertosDescRespondidoEmAsc(provaId);
        ProvaSubmissao minha = todas.stream().filter(s -> s.getStudentId().equals(alunoId)).findFirst().orElse(null);
        if (minha == null) {
            return 0;
        }
        Set<UUID> amigos = Set.copyOf(amizades.findFriendIds(alunoId, FriendshipStatus.ACCEPTED));
        List<UUID> superados = todas.stream()
                .filter(s -> amigos.contains(s.getStudentId()) && s.getPontuacao() < minha.getPontuacao())
                .map(ProvaSubmissao::getStudentId)
                .distinct()
                .toList();
        if (superados.isEmpty()) {
            return 0;
        }
        String nome = nome(alunoId);
        return notificacoes.enviar(superados, new NovaNotificacao(TipoNotificacao.AMIGO_SUPEROU_PROVA,
                nome + " passou você",
                nome + " fez " + minha.getPontuacao() + " pts em " + prova.getTitulo() + ".",
                "/client/provas/responder/" + provaId,
                "SUPEROU:" + alunoId + ":PROVA:" + provaId));
    }

    /**
     * Compara os acertos da semana do aluno antes e depois das linhas novas. Cada amigo que tinha acertos e ficou
     * para trás recebe um aviso, no máximo um por amigo e semana.
     */
    @Transactional
    public int avisarSuperacaoNaSemana(UUID alunoId, List<DesempenhoQuestao> linhas) {
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate fim = inicio.plusDays(6);
        List<UUID> novas = linhas.stream()
                .filter(l -> l.getStudentId().equals(alunoId) && l.isAcertou() && l.isRespondida()
                        && l.getFonte() != FonteDesempenho.REVISAO
                        && !l.getDia().isBefore(inicio) && !l.getDia().isAfter(fim))
                .map(DesempenhoQuestao::getId)
                .toList();
        if (novas.isEmpty()) {
            return 0;
        }
        List<UUID> amigos = amizades.findFriendIds(alunoId, FriendshipStatus.ACCEPTED);
        if (amigos.isEmpty()) {
            return 0;
        }
        long antes = desempenho.contarAcertosExceto(alunoId, inicio, fim, FonteDesempenho.REVISAO, hoje, novas);
        long depois = desempenho.contarAcertosExceto(alunoId, inicio, fim, FonteDesempenho.REVISAO, hoje,
                List.of(new UUID(0, 0)));
        if (depois <= antes) {
            return 0;
        }
        Map<UUID, ContagemAluno> contagens = desempenho
                .contarPorAluno(amigos, inicio, fim, FonteDesempenho.REVISAO, hoje).stream()
                .collect(Collectors.toMap(ContagemAluno::studentId, Function.identity()));
        List<UUID> superados = amigos.stream()
                .filter(amigo -> {
                    long acertos = contagens.containsKey(amigo) ? contagens.get(amigo).acertos() : 0;
                    return acertos > 0 && acertos >= antes && acertos < depois;
                })
                .toList();
        if (superados.isEmpty()) {
            return 0;
        }
        String nome = nome(alunoId);
        String semana = inicio.get(IsoFields.WEEK_BASED_YEAR) + "-W" + inicio.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return notificacoes.enviar(superados, new NovaNotificacao(TipoNotificacao.AMIGO_SUPEROU_SEMANA,
                nome + " passou você na semana",
                nome + " está com " + depois + " acertos nesta semana.",
                "/client/pontuacao",
                "SUPEROU:" + alunoId + ":SEMANA:" + semana));
    }

    /** TODOS e GRUPO: todos os alunos menos o autor. AMIGOS: só os amigos do autor. */
    private int enviarAoPublico(Prova prova, NovaNotificacao n) {
        if (prova.getVisibilidade() == VisibilidadeProva.TURMA) {
            return notificacoes.enviar(convocacoes.destinatarios(prova.getId()), n);
        }
        if (prova.getVisibilidade() == VisibilidadeProva.AMIGOS) {
            return notificacoes.enviar(amizades.findFriendIds(prova.getCriadorId(), FriendshipStatus.ACCEPTED), n);
        }
        return notificacoes.enviarATodos(prova.getCriadorId(), n);
    }

    /** Publicada já aberta e aberta pelo job usam a mesma chave: quem já foi avisado não recebe de novo. */
    private NovaNotificacao aberta(Prova prova, TipoNotificacao tipo, String titulo) {
        return new NovaNotificacao(tipo, titulo, prova.getTitulo() + " já pode ser respondida.",
                linkResponder(prova), "ABERTA:" + prova.getId());
    }

    private String quandoAbre(Prova prova) {
        String texto = "em " + prova.getDataAbertura().format(DIA);
        return prova.getHoraAbertura() == null ? texto : texto + " às " + prova.getHoraAbertura().format(HORA);
    }

    private static Instant abertura(Prova prova) {
        LocalTime hora = prova.getHoraAbertura() == null ? LocalTime.MIDNIGHT : prova.getHoraAbertura();
        return prova.getDataAbertura().atTime(hora).atZone(ClockConfig.FUSO).toInstant();
    }

    private static String linkResponder(Prova prova) {
        return "/client/provas/responder/" + prova.getId();
    }

    private String nome(UUID alunoId) {
        return alunos.findById(alunoId).map(Student::getName).map(n -> n.split(" ")[0]).orElse("Um amigo");
    }
}
