package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.RequisicaoInvalidaException;

public class CannotFriendYourselfException extends RequisicaoInvalidaException {
    public CannotFriendYourselfException() {
        super("Não é possível enviar uma solicitação de amizade para si mesmo");
    }
}
