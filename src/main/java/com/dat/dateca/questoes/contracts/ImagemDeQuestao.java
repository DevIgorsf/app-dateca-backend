package com.dat.dateca.questoes.contracts;

/**
 * Imagem guardada na própria questão ({@code conteudo}) ou no armazenamento de arquivos ({@code chave}).
 * Exatamente um dos dois é preenchido. {@code alternativa} é nula quando a imagem pertence ao enunciado.
 */
public record ImagemDeQuestao(byte[] conteudo, String chave, String contentType, Character alternativa) {
    public static ImagemDeQuestao embutida(byte[] conteudo) {
        return new ImagemDeQuestao(conteudo, null, null, null);
    }
}
