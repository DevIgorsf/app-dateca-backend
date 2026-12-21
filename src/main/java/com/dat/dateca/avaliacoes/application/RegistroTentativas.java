package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaTentativa;

import java.util.Optional;
import java.util.UUID;

/** Persistência usada pelos casos de uso da tentativa. */
public interface RegistroTentativas {
    Optional<Prova> prova(UUID id);

    /**
     * Carrega a prova com bloqueio de escrita até o fim da transação. Serializa início, envio e envio automático
     * de uma mesma prova.
     */
    Optional<Prova> travarProva(UUID id);

    Optional<ProvaTentativa> tentativa(UUID prova, UUID aluno);

    Optional<ProvaTentativa> tentativa(UUID id);

    ProvaTentativa iniciar(ProvaTentativa tentativa);

    void descartar(ProvaTentativa tentativa);

    boolean respondeu(UUID prova, UUID aluno);

    /** Submissões mais tentativas em andamento: uma tentativa iniciada já reserva a vaga. */
    long vagasOcupadas(UUID prova);

    ProvaSubmissao registrar(ProvaSubmissao submissao);

    Optional<ProvaSubmissao> submissao(UUID prova, UUID aluno);
}
