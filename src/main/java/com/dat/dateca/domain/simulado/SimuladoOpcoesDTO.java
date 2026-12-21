package com.dat.dateca.domain.simulado;

import java.util.List;

/**
 * O que dá para sortear agora. A mesma questão em várias provas conta uma vez.
 *
 * @param questoesNoBanco     total liberado ao aluno, sem filtros
 * @param questoesDisponiveis total com os filtros pedidos
 * @param situacoes           nomes de {@link FiltroSimulado.Situacao}
 */
public record SimuladoOpcoesDTO(
        long questoesNoBanco,
        long questoesDisponiveis,
        List<Opcao> disciplinas,
        List<Opcao> especialidades,
        List<Opcao> assuntos,
        List<Opcao> bancas,
        List<Opcao> anos,
        List<Opcao> situacoes
) {
    public record Opcao(String nome, long questoes) {
    }
}
