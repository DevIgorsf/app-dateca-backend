package com.dat.dateca.gamificacao.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.FaculdadesDosAlunos;
import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Faculdade contra faculdade, na semana (zera na segunda) ou no mês (zera no dia 1), no fuso de Brasília. A ordem é
 * pelos pontos por aluno que escolheu a faculdade, com a fórmula do ranking do mês, para faculdades de tamanhos
 * diferentes disputarem em pé de igualdade. Só aparecem as aprovadas com pelo menos {@link #MINIMO} alunos. O placar
 * mostra só totais, então quem saiu dos rankings também soma para a faculdade.
 */
@Service
@RequiredArgsConstructor
public class PlacarDasFaculdades {
    public static final int MINIMO = 3;
    static final int LINHAS = 50;

    public enum Periodo { SEMANA, MES }

    /** @param ativos alunos que pontuaram no período */
    public record Linha(int posicao, long faculdade, String nome, String sigla, String uf, int alunos, int ativos,
                        long pontos, double pontosPorAluno, boolean sua) {
    }

    /**
     * A faculdade do aluno. {@code linha} vem nula enquanto ela não está no placar: sugestão não aprovada ou menos
     * alunos que o mínimo, e então {@code faltam} diz quantos colegas faltam.
     */
    public record Sua(long faculdade, String nome, boolean aprovada, Linha linha, int faltam) {
    }

    /** {@code sua} vem nula para quem não informou a faculdade. */
    public record Placar(Periodo periodo, LocalDate inicio, LocalDate fim, int minimo, List<Linha> linhas, Sua sua) {
    }

    private final FaculdadesDosAlunos faculdades;
    private final AlunosDaConta alunos;
    private final EstudoDoAluno estudo;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Placar doAluno(ContaAutenticada conta, Periodo periodo) {
        UUID aluno = alunos.alunoDaConta(conta)
                .orElseThrow(() -> new AcessoNegadoException("O placar das faculdades é dos alunos."));
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = periodo == Periodo.MES ? hoje.withDayOfMonth(1) : PlacarDasTurmas.inicioDaSemana(hoje);
        LocalDate fim = periodo == Periodo.MES ? hoje.with(TemporalAdjusters.lastDayOfMonth()) : inicio.plusDays(6);

        Map<Long, FaculdadesDosAlunos.Identificacao> aprovadas = faculdades.aprovadas();
        Map<UUID, Long> escolhas = faculdades.alunosDasAprovadas();
        Map<Long, int[]> totais = new HashMap<>();
        escolhas.values().forEach(f -> totais.computeIfAbsent(f, k -> new int[2])[0]++);
        Map<Long, Long> pontos = new HashMap<>();
        if (!escolhas.isEmpty()) {
            for (var p : estudo.pontos(escolhas.keySet(), inicio, fim, hoje)) {
                Long faculdade = escolhas.get(p.aluno());
                if (faculdade == null) continue;
                pontos.merge(faculdade, p.total(), Long::sum);
                if (p.total() > 0) totais.get(faculdade)[1]++;
            }
        }
        var minha = faculdades.doAluno(aluno);
        Long suaId = minha.filter(FaculdadesDosAlunos.DoAluno::aprovada).map(d -> d.faculdade().id()).orElse(null);

        List<Linha> todas = new ArrayList<>();
        totais.forEach((id, t) -> {
            var f = aprovadas.get(id);
            if (f == null || t[0] < MINIMO) return;
            long total = pontos.getOrDefault(id, 0L);
            todas.add(new Linha(0, id, f.nome(), f.sigla(), f.uf(), t[0], t[1], total,
                    Math.round(total * 10.0 / t[0]) / 10.0, id.equals(suaId)));
        });
        todas.sort(Comparator.comparingDouble(Linha::pontosPorAluno).reversed()
                .thenComparing(Comparator.comparingInt(Linha::ativos).reversed())
                .thenComparing(Linha::nome));
        List<Linha> linhas = new ArrayList<>();
        Linha daSua = null;
        for (int i = 0; i < todas.size(); i++) {
            var l = todas.get(i);
            var posicionada = new Linha(i + 1, l.faculdade(), l.nome(), l.sigla(), l.uf(), l.alunos(), l.ativos(),
                    l.pontos(), l.pontosPorAluno(), l.sua());
            if (i < LINHAS) linhas.add(posicionada);
            if (l.sua()) daSua = posicionada;
        }
        Sua sua = null;
        if (minha.isPresent()) {
            var d = minha.get();
            int cadastrados = d.aprovada() && totais.containsKey(d.faculdade().id())
                    ? totais.get(d.faculdade().id())[0] : 0;
            sua = new Sua(d.faculdade().id(), d.faculdade().nome(), d.aprovada(), daSua,
                    d.aprovada() && daSua == null ? Math.max(0, MINIMO - cadastrados) : 0);
        }
        return new Placar(periodo, inicio, fim, MINIMO, linhas, sua);
    }
}
