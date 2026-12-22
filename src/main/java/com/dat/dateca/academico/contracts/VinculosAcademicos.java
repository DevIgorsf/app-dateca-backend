package com.dat.dateca.academico.contracts;

import java.util.Optional;

public interface VinculosAcademicos {
    VinculoConta daConta(long contaId, PerfilAcademico perfil);

    /** E-mail do perfil, bloqueado para alteração até o fim da transação em curso. */
    Optional<String> emailParaEnvio(long contaId, PerfilAcademico perfil);

    /** Nome do perfil vinculado à conta, se houver. */
    Optional<String> nome(long contaId, PerfilAcademico perfil);
}
