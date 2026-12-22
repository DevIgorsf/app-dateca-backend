package com.dat.dateca.acesso.domain;

/** O que um plano permite em um recurso. O limite só existe no modo LIMITADO. */
public record Beneficio(Recurso recurso, Modo modo, Integer limite) {
    public static final int LIMITE_MAXIMO = 100_000;

    public Beneficio {
        if (recurso == null || modo == null) throw new ConflitoDeAcesso("Informe o modo de cada recurso.");
        if (modo == Modo.LIMITADO && (limite == null || limite < 1 || limite > LIMITE_MAXIMO))
            throw new ConflitoDeAcesso(recurso.rotulo() + ": informe um limite entre 1 e " + LIMITE_MAXIMO + ".");
        if (modo != Modo.LIMITADO) limite = null;
    }

    public static Beneficio livre(Recurso recurso) {
        return new Beneficio(recurso, Modo.LIVRE, null);
    }

    /** Operações permitidas no período. Nulo quando não há limite. */
    public Integer permitidas() {
        return switch (modo) {
            case LIVRE -> null;
            case LIMITADO -> limite;
            case BLOQUEADO -> 0;
        };
    }

    /** Verdadeiro se este benefício permite mais que o outro. */
    public boolean melhorQue(Beneficio outro) {
        Integer meu = permitidas();
        Integer dele = outro.permitidas();
        if (meu == null) return dele != null;
        return dele != null && meu > dele;
    }

    /** Verdadeiro se o consumo já passou do que o benefício permite no período. */
    public boolean excedidoPor(long consumo) {
        Integer permitidas = permitidas();
        return permitidas != null && consumo > permitidas;
    }

    public String resumo() {
        return recurso.rotulo() + ": " + switch (modo) {
            case LIVRE -> "sem limite";
            case BLOQUEADO -> "bloqueado";
            case LIMITADO -> "até " + limite + switch (recurso.janela()) {
                case DIA -> " por dia";
                case MES -> " por mês";
                case TOTAL -> " no total";
            };
        };
    }
}
