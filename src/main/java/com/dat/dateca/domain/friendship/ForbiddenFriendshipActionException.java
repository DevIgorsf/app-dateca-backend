package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.AcessoNegadoException;

public class ForbiddenFriendshipActionException extends AcessoNegadoException {
    public ForbiddenFriendshipActionException(String message) {
        super(message);
    }
}
