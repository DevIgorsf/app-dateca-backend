package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.academico.contracts.Turmas;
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
import java.util.Collection;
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
    private final Turmas turmas;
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
        participantes.retainAll(alunos.visiveisNoRanking(participantes, aluno));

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

    /** Linhas mostradas no ranking do mês. A linha do aluno vem à parte quando fica fora. */
    static final int LINHAS_DO_MES = 100;

    /** Pontos do mês corrente, de todos os alunos que pontuaram. Zera no dia 1, no fuso de Brasília. */
    @Transactional(readOnly = true)
    public RankingDePontosDTO rankingDoMes(UUID current) {
        UUID aluno = exigirAluno(current);
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = hoje.withDayOfMonth(1);
        LocalDate fim = hoje.with(TemporalAdjusters.lastDayOfMonth());
        Map<UUID, EstudoDoAluno.Pontos> pontos = porAluno(estudo.pontos(null, inicio, fim, hoje));
        Set<UUID> participantes = new LinkedHashSet<>(pontos.keySet());
        participantes.add(aluno);
        return ranking(inicio, fim, alunos.visiveisNoRanking(participantes, aluno), pontos, aluno, LINHAS_DO_MES);
    }

    /**
     * Pontos da semana dos alunos matriculados na turma, que precisa ser do aluno. Sem turma pedida, usa a primeira
     * em ordem de nome.
     */
    @Transactional(readOnly = true)
    public LigaDaTurmaDTO liga(UUID current, UUID turma) {
        UUID aluno = exigirAluno(current);
        List<LigaDaTurmaDTO.Turma> minhas = turmas.doAluno(aluno).stream()
                .map(t -> new LigaDaTurmaDTO.Turma(t.id(), t.nome())).toList();
        if (minhas.isEmpty()) {
            if (turma != null) throw new NaoEncontradoException("Turma não encontrada");
            return new LigaDaTurmaDTO(minhas, null, null);
        }
        LigaDaTurmaDTO.Turma escolhida = turma == null ? minhas.getFirst() : minhas.stream()
                .filter(t -> t.id().equals(turma)).findFirst()
                .orElseThrow(() -> new NaoEncontradoException("Turma não encontrada"));
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = inicioDaSemana(hoje);
        LocalDate fim = inicio.plusDays(6);
        Set<UUID> membros = new LinkedHashSet<>();
        turmas.matriculados(escolhida.id()).forEach(m -> membros.add(m.id()));
        membros.add(aluno);
        List<UUID> visiveis = alunos.visiveisNoRanking(membros, aluno);
        Map<UUID, EstudoDoAluno.Pontos> pontos = porAluno(estudo.pontos(visiveis, inicio, fim, hoje));
        return new LigaDaTurmaDTO(minhas, escolhida,
                ranking(inicio, fim, visiveis, pontos, aluno, Integer.MAX_VALUE));
    }

    private RankingDePontosDTO ranking(LocalDate inicio, LocalDate fim, Collection<UUID> participantes,
                                       Map<UUID, EstudoDoAluno.Pontos> pontos, UUID aluno, int limite) {
        Map<UUID, String> nomes = alunos.nomes(participantes);
        List<UUID> ordem = participantes.stream()
                .sorted(Comparator.comparingLong((UUID id) -> total(pontos.get(id))).reversed()
                        .thenComparing(Comparator.comparingLong(
                                (UUID id) -> pontos.containsKey(id) ? pontos.get(id).acertosDePrimeira() : 0).reversed())
                        .thenComparing(id -> nomes.getOrDefault(id, "")))
                .toList();
        List<RankingDePontosDTO.Linha> linhas = new ArrayList<>();
        RankingDePontosDTO.Linha voce = null;
        for (int i = 0; i < ordem.size(); i++) {
            UUID id = ordem.get(i);
            var linha = linha(i + 1, id, nomes.getOrDefault(id, "Aluno"), pontos.get(id), id.equals(aluno));
            if (i < limite) linhas.add(linha);
            if (linha.voce()) voce = linha;
        }
        return new RankingDePontosDTO(inicio, fim, linhas, voce);
    }

    private static RankingDePontosDTO.Linha linha(int posicao, UUID id, String nome, EstudoDoAluno.Pontos p,
                                                  boolean voce) {
        if (p == null) return new RankingDePontosDTO.Linha(posicao, id, nome, 0, 0, 0, 0, 0, voce);
        return new RankingDePontosDTO.Linha(posicao, id, nome, p.total(), p.primeiras(), p.acertosDePrimeira(),
                p.revisoes(), p.dias(), voce);
    }

    private static long total(EstudoDoAluno.Pontos pontos) {
        return pontos == null ? 0 : pontos.total();
    }

    private static Map<UUID, EstudoDoAluno.Pontos> porAluno(List<EstudoDoAluno.Pontos> pontos) {
        return pontos.stream().collect(Collectors.toMap(EstudoDoAluno.Pontos::aluno, Function.identity()));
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
