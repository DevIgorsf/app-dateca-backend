package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.aprendizado.contracts.DesempenhoRegistrado;
import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.social.contracts.Amizades;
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

    private final EstudoDoAluno estudo;
    private final ConquistaAlunoRepository conquistas;
    private final MetaSemanalRepository metas;
    private final Amizades amizades;
    private final PerfisDeAlunos alunos;
    private final EntityManager entityManager;
    private final Clock clock;

    /** Síncrono, na transação que gravou as respostas: conquistas novas saem junto com a resposta. */
    @EventListener
    public void aoRegistrarDesempenho(DesempenhoRegistrado evento) {
        evento.respostas().stream().map(DesempenhoRegistrado.Resposta::aluno).distinct().forEach(this::desbloquear);
    }

    @Transactional
    public ProgressoDTO progresso(UUID current) {
        UUID aluno = exigirAluno(current);
        List<ConquistaDTO> novas = desbloquear(aluno);
        return new ProgressoDTO(sequencia(aluno), meta(aluno), conquistas.findByStudentId(aluno).size(),
                Conquista.values().length, novas);
    }

    /** Catálogo inteiro, desbloqueadas primeiro (mais recentes antes), depois as bloqueadas na ordem do catálogo. */
    @Transactional
    public List<ConquistaDTO> conquistas(UUID current) {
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
    public MetaSemanalDTO definirMeta(MetaSemanalForm form, UUID current) {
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
    public RankingSemanalDTO rankingSemanal(UUID current) {
        UUID aluno = exigirAluno(current);
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = inicioDaSemana(hoje);
        LocalDate fim = inicio.plusDays(6);

        Set<UUID> participantes = new LinkedHashSet<>();
        participantes.add(aluno);
        participantes.addAll(amizades.amigosDe(aluno));

        Map<UUID, EstudoDoAluno.Periodo> contagens = estudo.noPeriodo(participantes, inicio, fim, hoje).stream()
                .collect(Collectors.toMap(EstudoDoAluno.Periodo::aluno, Function.identity()));
        Map<UUID, String> nomes = alunos.nomes(participantes);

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
        var totais = estudo.totais(aluno, hoje, Conquista.MINIMO_QUESTOES_GABARITO);
        return new EstatisticasAluno(totais.respondidas(), sequencia(aluno), totais.provas(), totais.simulados(),
                totais.revisoes(), totais.gabaritou(), totais.dominadas(), meta.feitas() >= meta.questoes());
    }

    private SequenciaEstudo sequencia(UUID aluno) {
        return SequenciaEstudo.calcular(estudo.diasDeEstudo(aluno), LocalDate.now(clock));
    }

    private MetaSemanalDTO meta(UUID aluno) {
        LocalDate inicio = inicioDaSemana(LocalDate.now(clock));
        LocalDate fim = inicio.plusDays(6);
        long feitas = estudo.respondidas(aluno, inicio, fim);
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

    private static long acertos(EstudoDoAluno.Periodo contagem) {
        return contagem == null ? 0 : contagem.acertos();
    }

    private static long respondidas(EstudoDoAluno.Periodo contagem) {
        return contagem == null ? 0 : contagem.respondidas();
    }

    private static UUID exigirAluno(UUID current) {
        if (current == null) {
            throw new AcessoNegadoException("Apenas alunos têm sequência, metas e conquistas");
        }
        return current;
    }
}
