package com.dat.dateca.domain.simulado;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Recorte do banco. Um campo nulo não filtra. */
public record FiltroSimulado(String disciplina, String especialidade, String assunto, String banca, Integer ano,
                             Situacao situacao) {

    public enum Situacao {
        NAO_RESPONDIDAS("Não respondidas"),
        /** A última resposta do aluno à questão estava errada. */
        ERRADAS("Erradas");

        private final String rotulo;

        Situacao(String rotulo) {
            this.rotulo = rotulo;
        }
    }

    public FiltroSimulado {
        disciplina = limpar(disciplina);
        especialidade = limpar(especialidade);
        assunto = limpar(assunto);
        banca = limpar(banca);
    }

    static String limpar(String texto) {
        return texto == null || texto.isBlank() ? null : texto.strip();
    }

    /** Para mostrar ao aluno. Vazio quando o simulado usa o banco inteiro. */
    List<String> rotulos(String topicoAntigo) {
        return Stream.of(disciplina, topicoAntigo, especialidade, assunto, banca, ano == null ? null : ano.toString(),
                situacao == null ? null : situacao.rotulo).filter(Objects::nonNull).toList();
    }
}
