package com.dat.dateca.questoes.contracts;

/** Destino das provas importadas. O módulo Questões guarda o cadastro e o histórico dos segmentos. */
public interface SegmentosDoBanco {
    /** Medicina. Recebe o conteúdo criado sem escolha de segmento. */
    long PADRAO = 1;

    /** Recusa, com conflito, o segmento que não existe ou está inativo. */
    void exigirDisponivel(long segmento);

    /** Registra a mudança no histórico dos dois segmentos, depois de conferir o destino. */
    void mudarProva(Mudanca mudanca, long autor);

    record Mudanca(String titulo, int questoes, long de, long para) {}
}
