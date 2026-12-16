package com.dat.dateca.domain.simulado;

import java.util.List;

/**
 * O que dá para sortear agora. As contagens já descontam as questões repetidas entre provas.
 *
 * @param topicos tópicos da disciplina pedida (ou de todas)
 */
public record SimuladoOpcoesDTO(
        long questoesDisponiveis,
        List<Opcao> disciplinas,
        List<Opcao> topicos
) {
    public record Opcao(String nome, long questoes) {
    }
}
