package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaSubmissao;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistência usada para decidir os avisos de prova. */
public interface RegistroAvisos {
    Optional<Prova> prova(UUID id);

    List<Prova> publicadasComAbertura(LocalDate de, LocalDate ate);

    /** Só uma chamada por prova devolve verdadeiro, mesmo com várias instâncias. */
    boolean reivindicarAbertura(UUID prova, Instant agora);

    List<ProvaSubmissao> entregasPorAcertos(UUID prova);
}
