package com.dat.dateca.avisos.domain;

import java.time.Instant;
import java.util.Objects;

/** Aviso gravado na caixa de um destinatário. */
public record Notificacao(long id, Categoria categoria, String titulo, String mensagem, String link, Instant criadaEm,
                          Instant lidaEm) {

    public boolean lida() {
        return lidaEm != null;
    }

    /**
     * Conteúdo de uma notificação ainda sem destinatário. A {@code chave} não é entregue duas vezes na mesma caixa.
     * Título e mensagem longos demais, por nomes digitados pelos usuários, são encurtados; link e chave são do código.
     */
    public record Nova(Categoria categoria, String titulo, String mensagem, String link, String chave) {
        public static final int TITULO = 200;
        public static final int MENSAGEM = 500;
        public static final int LINK = 200;
        public static final int CHAVE = 120;

        public Nova {
            Objects.requireNonNull(categoria, "categoria");
            titulo = encurtar(obrigatorio(titulo, "título"), TITULO);
            mensagem = encurtar(obrigatorio(mensagem, "mensagem"), MENSAGEM);
            chave = obrigatorio(chave, "chave");
            if (chave.length() > CHAVE) throw new IllegalArgumentException("Chave do aviso longa demais: " + chave);
            if (link != null && (link.length() > LINK || !link.startsWith("/")))
                throw new IllegalArgumentException("Link do aviso deve ser uma rota do app: " + link);
        }

        private static String obrigatorio(String texto, String campo) {
            if (texto == null || texto.isBlank()) throw new IllegalArgumentException("Aviso sem " + campo);
            return texto.strip();
        }

        private static String encurtar(String texto, int limite) {
            return texto.length() <= limite ? texto : texto.substring(0, limite - 1) + "…";
        }
    }
}
