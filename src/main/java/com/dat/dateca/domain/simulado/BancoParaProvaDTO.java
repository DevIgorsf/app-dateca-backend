package com.dat.dateca.domain.simulado;

import java.util.List;
import java.util.UUID;

/**
 * Questões do banco oficial que o aluno pode pôr na prova dele, sem o gabarito. A mesma questão em várias provas
 * aparece uma vez.
 *
 * @param total questões com os filtros e o texto pedidos
 */
public record BancoParaProvaDTO(long total, int pagina, int tamanho, List<Item> itens, SimuladoOpcoesDTO opcoes) {
    public record Item(UUID id, String enunciado, List<String> alternativas, String banca, Integer ano,
                       String disciplina, String especialidade, String assunto) {
    }
}
