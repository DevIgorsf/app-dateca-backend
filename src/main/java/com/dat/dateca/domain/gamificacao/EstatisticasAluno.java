package com.dat.dateca.domain.gamificacao;

/**
 * O que as conquistas olham. Montado por {@link GamificacaoService}; as regras ficam em {@link Conquista}.
 *
 * @param respondidas      questões respondidas (em branco não conta), de qualquer fonte
 * @param provaGabaritada  acertou tudo numa prova com pelo menos {@link Conquista#MINIMO_QUESTOES_GABARITO}
 *                         questões, com o gabarito já liberado
 * @param dominadas        questões que saíram do caderno de erros
 * @param metaDaSemana     já bateu a meta da semana atual
 */
public record EstatisticasAluno(
        long respondidas,
        SequenciaEstudo sequencia,
        long provas,
        long simulados,
        long revisoes,
        boolean provaGabaritada,
        long dominadas,
        boolean metaDaSemana
) {
}
