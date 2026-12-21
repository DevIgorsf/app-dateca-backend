package com.dat.dateca.avaliacoes.contracts;

import java.util.UUID;
import java.util.List;

public interface ProvasPublicadas {
    /** Todas as provas publicadas, das mais recentes para as mais antigas. */
    List<ProvaPublicada> todas();

    /** Provas publicadas importadas pela conta, das mais recentes para as mais antigas. */
    List<ProvaPublicada> importadasPor(long contaId);

    /** Todas as provas importadas pela conta, publicadas ou não. */
    List<UUID> idsImportadasPor(long contaId);
}
