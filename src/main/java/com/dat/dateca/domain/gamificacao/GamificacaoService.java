package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.domain.caderno.CadernoItemRepository;
import com.dat.dateca.domain.desempenho.ContagemAluno;
import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.DesempenhoRegistradoEvent;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.friendship.FriendshipStatus;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Sequência de estudo, meta semanal, conquistas e ranking semanal entre amigos. */
@Service
@RequiredArgsConstructor
public class GamificacaoService {

    /** Para contar "desde sempre" num {@code between}. */
    private static final LocalDate INICIO = LocalDate.of(2000, 1, 1);

    private final DesempenhoQuestaoRepository desempenho;
    private final ConquistaAlunoRepository conquistas;
    private final MetaSemanalRepository metas;
    private final CadernoItemRepository caderno;
    private final FriendshipRepository amizades;
    private final StudentRepository alunos;
    private final EntityManager entityManager;
    private final Clock clock;

    /** Síncrono, na transação que gravou as respostas: conquistas novas saem junto com a resposta. */
    @EventListener
    public void aoRegistrarDesempenho(DesempenhoRegistradoEvent evento) {
        evento.linhas().stream().map(DesempenhoQuestao::getStudentId).distinct().forEach(this::desbloquear);
    }

    @Transactional
    public ProgressoDTO progresso(Student current) {
        UUID aluno = exigirAluno(current);
        List<ConquistaDTO> novas = desbloquear(aluno);
        return new ProgressoDTO(sequencia(aluno), meta(aluno), conquistas.findByStudentId(aluno).size(),
                Conquista.values().length, novas);
    }

    /** Catálogo inteiro, desbloqueadas primeiro (mais recentes antes), depois as bloqueadas na ordem do catálogo. */
    @Transactional
    public List<ConquistaDTO> conquistas(Student current) {
        UUID aluno = exigirAluno(current);
        desbloquear(aluno);
        Map<Conquista, Instant> desbloqueadas = conquistas.findByStudentId(aluno).stream()
                .collect(Collectors.toMap(ConquistaAluno::getCodigo, ConquistaAluno::getDesbloqueadaEm));
        return java.util.Arrays.stream(Conquista.values())
                .map(c -> dto(c, desbloqueadas.get(c)))
                .sorted(Comparator.comparing((ConquistaDTO c) -> c.desbloqueadaEm() == null)
                        .thenComparing(ConquistaDTO::desbloqueadaEm, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Transactional
    public MetaSemanalDTO definirMeta(MetaSemanalForm form, Student current) {
        UUID aluno = exigirAluno(current);
        Instant agora = clock.instant();
        metas.findById(aluno).ifPresentOrElse(
                meta -> meta.definir(form.questoes(), agora),
                () -> metas.save(new MetaSemanal(aluno, form.questoes(), agora)));
        entityManager.flush();
        desbloquear(aluno);
        return meta(aluno);
    }

    @Transactional(readOnly = true)
    public RankingSemanalDTO rankingSemanal(Student current) {
        UUID aluno = exigirAluno(current);
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = inicioDaSemana(hoje);
        LocalDate fim = inicio.plusDays(6);

        Set<UUID> participantes = new LinkedHashSet<>();
        participantes.add(aluno);
        participantes.addAll(amizades.findFriendIds(aluno, FriendshipStatus.ACCEPTED));

        Map<UUID, ContagemAluno> contagens = desempenho
                .contarPorAluno(participantes, inicio, fim, FonteDesempenho.REVISAO, hoje).stream()
                .collect(Collectors.toMap(ContagemAluno::studentId, Function.identity()));
        Map<UUID, String> nomes = alunos.findAllById(participantes).stream()
                .collect(Collectors.toMap(Student::getId, Student::getName));

        List<RankingSemanalDTO.Linha> linhas = new ArrayList<>();
        participantes.stream()
                .sorted(Comparator.comparingLong((UUID id) -> acertos(contagens.get(id))).reversed()
                        .thenComparing(Comparator.comparingLong((UUID id) -> respondidas(contagens.get(id))).reversed())
                        .thenComparing(id -> nomes.getOrDefault(id, "")))
                .forEach(id -> linhas.add(new RankingSemanalDTO.Linha(linhas.size() + 1, id,
                        nomes.getOrDefault(id, "Aluno"), acertos(contagens.get(id)), respondidas(contagens.get(id)),
                        id.equals(aluno))));
        return new RankingSemanalDTO(inicio, fim, linhas);
    }

    /**
     * Desbloqueia o que o aluno já alcançou. Idempotente: {@code INSERT IGNORE} na chave (aluno, código) mantém a
     * data do primeiro desbloqueio e não derruba a transação se duas requisições desbloquearem ao mesmo tempo.
     *
     * @return as conquistas desbloqueadas agora
     */
    List<ConquistaDTO> desbloquear(UUID aluno) {
        Set<Conquista> jaTem = conquistas.findByStudentId(aluno).stream()
                .map(ConquistaAluno::getCodigo).collect(Collectors.toSet());
        if (jaTem.size() == Conquista.values().length) {
            return List.of();
        }
        EstatisticasAluno estatisticas = estatisticas(aluno);
        Instant agora = clock.instant();
        List<ConquistaDTO> novas = new ArrayList<>();
        for (Conquista conquista : Conquista.values()) {
            if (jaTem.contains(conquista) || !conquista.alcancada(estatisticas)) {
                continue;
            }
            int gravadas = entityManager.createNativeQuery(
                            "INSERT IGNORE INTO conquista_aluno (student_id, codigo, desbloqueada_em) VALUES (?1, ?2, ?3)")
                    .setParameter(1, aluno)
                    .setParameter(2, conquista.name())
                    .setParameter(3, agora)
                    .executeUpdate();
            if (gravadas > 0) {
                novas.add(dto(conquista, agora));
            }
        }
        return novas;
    }

    EstatisticasAluno estatisticas(UUID aluno) {
        LocalDate hoje = LocalDate.now(clock);
        MetaSemanalDTO meta = meta(aluno);
        return new EstatisticasAluno(
                desempenho.contarRespondidas(aluno, INICIO, hoje),
                sequencia(aluno),
                desempenho.contarReferencias(aluno, FonteDesempenho.PROVA),
                desempenho.contarReferencias(aluno, FonteDesempenho.SIMULADO),
                desempenho.contarReferencias(aluno, FonteDesempenho.REVISAO),
                !desempenho.referenciasGabaritadas(aluno, FonteDesempenho.PROVA,
                        Conquista.MINIMO_QUESTOES_GABARITO, hoje).isEmpty(),
                caderno.countByStudentIdAndConcluidoEmIsNotNull(aluno),
                meta.feitas() >= meta.questoes());
    }

    private SequenciaEstudo sequencia(UUID aluno) {
        return SequenciaEstudo.calcular(desempenho.diasDeEstudo(aluno), LocalDate.now(clock));
    }

    private MetaSemanalDTO meta(UUID aluno) {
        LocalDate inicio = inicioDaSemana(LocalDate.now(clock));
        LocalDate fim = inicio.plusDays(6);
        long feitas = desempenho.contarRespondidas(aluno, inicio, fim);
        return metas.findById(aluno)
                .map(m -> new MetaSemanalDTO(m.getQuestoes(), true, feitas, inicio, fim))
                .orElseGet(() -> new MetaSemanalDTO(MetaSemanal.PADRAO, false, feitas, inicio, fim));
    }

    static LocalDate inicioDaSemana(LocalDate dia) {
        return dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static ConquistaDTO dto(Conquista conquista, Instant desbloqueadaEm) {
        return new ConquistaDTO(conquista.name(), conquista.getTitulo(), conquista.getDescricao(),
                conquista.getIcone(), desbloqueadaEm);
    }

    private static long acertos(ContagemAluno contagem) {
        return contagem == null ? 0 : contagem.acertos();
    }

    private static long respondidas(ContagemAluno contagem) {
        return contagem == null ? 0 : contagem.respondidas();
    }

    private static UUID exigirAluno(Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos têm sequência, metas e conquistas");
        }
        return current.getId();
    }
}
