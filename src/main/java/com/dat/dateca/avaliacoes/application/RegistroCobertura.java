package com.dat.dateca.avaliacoes.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Questões do banco oficial com o que já foi revisado, metas por área e conferência de gabarito. */
public interface RegistroCobertura {
    /** Uma linha por questão das versões atuais do banco oficial no segmento. A chave une as cópias. */
    List<Questao> questoes(long segmento);

    List<Meta> metas();

    void substituirMetas(List<Meta> metas);

    /** Prova oficial e versão atual, se existir. */
    Optional<ProvaOficial> prova(UUID id);

    Optional<Conferencia> conferencia(UUID prova);

    void conferir(UUID prova, long autor);

    void desfazerConferencia(UUID prova);

    record Questao(UUID chave, String area, boolean classificada, String banca, Integer ano, boolean comentada, boolean conferida) {}

    record Meta(String area, int minimo) {}

    record ProvaOficial(UUID id, boolean atual) {}

    record Conferencia(long autor, Instant em) {}
}
