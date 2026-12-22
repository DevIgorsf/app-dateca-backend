package com.dat.dateca.gamificacao.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

/**
 * Meta semanal coletiva da turma: quantas questões a turma inteira responde de segunda a domingo, no fuso de
 * Brasília. O professor define; sem definição, vale {@link #POR_ALUNO} por aluno matriculado. Conta as questões
 * respondidas pelos matriculados, sem revisões, pelo mesmo critério da liga. Alunos fora do ranking também contam:
 * a meta mostra só o total.
 */
@Service
@RequiredArgsConstructor
public class MetaDaTurma {
    public static final int POR_ALUNO = 30;
    public static final int MINIMO = 1;
    public static final int MAXIMO = 100_000;

    /**
     * @param definida falso quando vale o padrão
     * @param feitas   questões respondidas pela turma nesta semana
     * @param alunos   matriculados
     */
    public record Meta(int questoes, boolean definida, long feitas, int alunos, LocalDate semanaInicio,
                       LocalDate semanaFim) {
    }

    private final Turmas turmas;
    private final AlunosDaConta contas;
    private final EstudoDoAluno estudo;
    private final MetasDasTurmas metas;
    private final Clock clock;

    @Transactional
    public Meta doDocente(ContaAutenticada conta, UUID turma) {
        turmas.reservar(conta, turma);
        return calcular(turma);
    }

    @Transactional
    public Meta definir(ContaAutenticada conta, UUID turma, Integer questoes) {
        if (questoes == null || questoes < MINIMO || questoes > MAXIMO) {
            throw new RequisicaoInvalidaException("A meta da turma vai de " + MINIMO + " a " + MAXIMO + " questões");
        }
        turmas.reservarAtiva(conta, turma);
        metas.definir(turma, questoes, conta.contaId(), LocalDateTime.now(clock));
        return calcular(turma);
    }

    /** Para o aluno, só de turma em que ele está matriculado. */
    @Transactional(readOnly = true)
    public Meta doAluno(ContaAutenticada conta, UUID turma) {
        UUID aluno = contas.alunoDaConta(conta)
                .orElseThrow(() -> new AcessoNegadoException("Apenas alunos veem a meta da sua turma"));
        if (turmas.doAluno(aluno).stream().noneMatch(t -> t.id().equals(turma))) {
            throw new NaoEncontradoException("Turma não encontrada");
        }
        return calcular(turma);
    }

    private Meta calcular(UUID turma) {
        LocalDate hoje = LocalDate.now(clock);
        LocalDate inicio = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate fim = inicio.plusDays(6);
        List<UUID> membros = turmas.matriculados(turma).stream().map(AlunoDaTurma::id).toList();
        long feitas = membros.isEmpty() ? 0 : estudo.noPeriodo(membros, inicio, fim, hoje).stream()
                .mapToLong(EstudoDoAluno.Periodo::respondidas).sum();
        var definida = metas.questoes(turma);
        return new Meta(alvo(definida, membros.size()), definida.isPresent(), feitas, membros.size(), inicio, fim);
    }

    /** A meta definida ou, sem ela, o padrão por aluno matriculado. */
    static int alvo(java.util.Optional<Integer> definida, int alunos) {
        return definida.orElse(Math.max(1, alunos) * POR_ALUNO);
    }
}
