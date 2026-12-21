package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.aprendizado.contracts.EstudoDoAluno;
import com.dat.dateca.domain.caderno.CadernoItemRepository;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class EstudoDoAlunoJpa implements EstudoDoAluno {
    /** Para contar "desde sempre" num {@code between}. */
    private static final LocalDate INICIO = LocalDate.of(2000, 1, 1);
    /** "in ()" é inválido no MySQL. */
    private static final List<UUID> NENHUMA = List.of(new UUID(0, 0));

    private final DesempenhoQuestaoRepository desempenho;
    private final CadernoItemRepository caderno;

    @Override
    public List<LocalDate> diasDeEstudo(UUID aluno) {
        return desempenho.diasDeEstudo(aluno);
    }

    @Override
    public long respondidas(UUID aluno, LocalDate de, LocalDate ate) {
        return desempenho.contarRespondidas(aluno, de, ate);
    }

    @Override
    public Totais totais(UUID aluno, LocalDate hoje, long minimoGabarito) {
        return new Totais(desempenho.contarRespondidas(aluno, INICIO, hoje),
                desempenho.contarReferencias(aluno, FonteDesempenho.PROVA),
                desempenho.contarReferencias(aluno, FonteDesempenho.SIMULADO),
                desempenho.contarReferencias(aluno, FonteDesempenho.REVISAO),
                !desempenho.referenciasGabaritadas(aluno, FonteDesempenho.PROVA, minimoGabarito, hoje).isEmpty(),
                caderno.countByStudentIdAndConcluidoEmIsNotNull(aluno));
    }

    @Override
    public List<Periodo> noPeriodo(Collection<UUID> alunos, LocalDate de, LocalDate ate, LocalDate hoje) {
        if (alunos.isEmpty()) return List.of();
        return desempenho.contarPorAluno(alunos, de, ate, FonteDesempenho.REVISAO, hoje).stream()
                .map(c -> new Periodo(c.studentId(), c.respondidas(), c.acertos())).toList();
    }

    @Override
    public long acertosExceto(UUID aluno, LocalDate de, LocalDate ate, LocalDate hoje, Collection<UUID> respostas) {
        return desempenho.contarAcertosExceto(aluno, de, ate, FonteDesempenho.REVISAO, hoje,
                respostas.isEmpty() ? NENHUMA : respostas);
    }
}
