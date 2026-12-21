package com.dat.dateca.avisos.contracts;

/** Conteúdo pronto de um aviso. A mesma {@code chave} não é entregue duas vezes ao mesmo aluno. */
public record Aviso(CategoriaAviso categoria, String titulo, String mensagem, String link, String chave) {
}
