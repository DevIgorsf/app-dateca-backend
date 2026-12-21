package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.AcessoNegadoException;

public class BlockedUserException extends AcessoNegadoException {
    public BlockedUserException() {
        super("Esta interação não é permitida pois há um bloqueio entre os usuários");
    }
}
