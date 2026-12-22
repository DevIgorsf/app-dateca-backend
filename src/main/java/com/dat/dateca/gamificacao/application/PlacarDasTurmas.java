package com.dat.dateca.gamificacao.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.InstituicoesDasTurmas;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Placar entre as turmas ativas de uma instituição numa semana, de segunda a domingo no fuso de Brasília. A ordem é
 * pelos pontos por aluno matriculado, com a mesma fórmula do ranking do mês, para turmas de tamanhos diferentes
 * disputarem em pé de igualdade. Mostra só totais por turma: alunos fora do ranking também contam.
 */
@Service
@RequiredArgsConstructor
public class PlacarDasTurmas {
    /**
     * @param ativos        alunos que responderam ao menos uma questão na semana
     * @param respondidas   questões respondidas, sem revisões
     * @param taxaAcerto    acertos sobre respondidas, em %; nula sem respostas
     * @param pontosPorAluno pontos da semana divididos pelos matriculados, com uma casa
     */
    public record Linha(int posicao, UUID turma, String nome, String professor, int alunos, int ativos,
                        long respondidas, long acertos, Double taxaAcerto, long pontos, double pontosPorAluno,
                        int meta, boolean metaBatida) {
    }

    public record Placar(long instituicao, String nome, LocalDate inicio, LocalDate fim, List<Linha> turmas) {
    }

    private final InstituicoesDasTurmas instituicoes;
    private final Turmas turmas;
    private final EstudoDoAluno estudo;
    private final MetasDasTurmas metas;
    private final Clock clock;

    /** Placar da semana corrente para o gestor da instituição. */
    @Transactional(readOnly = true)
    public Placar doGestor(ContaAutenticada conta) {
        if (conta.papel() != Papel.GESTOR) throw new AcessoNegadoException("Acesso restrito à gestão da instituição.");
        var gestao = instituicoes.gestao(conta.contaId())
                .orElseThrow(() -> new AcessoNegadoException("Sua conta não gerencia nenhuma instituição."));
        return daSemana(gestao.instituicao(), gestao.nome(), inicioDaSemana(LocalDate.now(clock)));
    }

    /** Placar de uma semana, a partir da segunda-feira informada. Não confere quem pede. */
    @Transactional(readOnly = true)
    public Placar daSemana(long instituicao, String nome, LocalDate segunda) {
        LocalDate hoje = LocalDate.now(clock);
        LocalDate fim = segunda.plusDays(6);
        List<Linha> linhas = new ArrayList<>();
        for (var t : turmas.turmasDaInstituicao(instituicao)) {
            if (!t.turma().ativa()) continue;
            List<UUID> membros = turmas.matriculados(t.turma().id()).stream().map(AlunoDaTurma::id).toList();
            Map<UUID, EstudoDoAluno.Periodo> periodo = membros.isEmpty() ? Map.of()
                    : estudo.noPeriodo(membros, segunda, fim, hoje).stream()
                    .collect(Collectors.toMap(EstudoDoAluno.Periodo::aluno, Function.identity()));
            Map<UUID, EstudoDoAluno.Pontos> pontos = membros.isEmpty() ? Map.of()
                    : estudo.pontos(membros, segunda, fim, hoje).stream()
                    .collect(Collectors.toMap(EstudoDoAluno.Pontos::aluno, Function.identity()));
            Set<UUID> ativos = new HashSet<>(periodo.keySet());
            pontos.values().stream().filter(p -> p.dias() > 0).forEach(p -> ativos.add(p.aluno()));
            long respondidas = periodo.values().stream().mapToLong(EstudoDoAluno.Periodo::respondidas).sum();
            long acertos = periodo.values().stream().mapToLong(EstudoDoAluno.Periodo::acertos).sum();
            long total = pontos.values().stream().mapToLong(EstudoDoAluno.Pontos::total).sum();
            int meta = MetaDaTurma.alvo(metas.questoes(t.turma().id()), membros.size());
            linhas.add(new Linha(0, t.turma().id(), t.turma().nome(), t.professor(), membros.size(), ativos.size(),
                    respondidas, acertos, respondidas == 0 ? null : Math.round(acertos * 1000.0 / respondidas) / 10.0,
                    total, membros.isEmpty() ? 0 : Math.round(total * 10.0 / membros.size()) / 10.0, meta,
                    respondidas >= meta));
        }
        linhas.sort(Comparator.comparingDouble(Linha::pontosPorAluno).reversed()
                .thenComparing(Comparator.comparingInt(Linha::ativos).reversed())
                .thenComparing(Linha::nome));
        List<Linha> placar = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            var l = linhas.get(i);
            placar.add(new Linha(i + 1, l.turma(), l.nome(), l.professor(), l.alunos(), l.ativos(), l.respondidas(),
                    l.acertos(), l.taxaAcerto(), l.pontos(), l.pontosPorAluno(), l.meta(), l.metaBatida()));
        }
        return new Placar(instituicao, nome, segunda, fim, placar);
    }

    public static LocalDate inicioDaSemana(LocalDate dia) {
        return dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
