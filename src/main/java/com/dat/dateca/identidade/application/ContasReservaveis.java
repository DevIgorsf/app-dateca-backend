package com.dat.dateca.identidade.application;

import com.dat.dateca.domain.user.User;

import java.util.Optional;

/** Persistência das contas usada pelos casos de uso de acesso. */
public interface ContasReservaveis {
    Optional<User> buscar(long id);

    /** Carrega a conta com bloqueio de escrita até o fim da transação. */
    Optional<User> reservar(long id);

    /** Envia as alterações ao banco antes de leituras feitas por outros adaptadores na mesma transação. */
    void gravar();
}
