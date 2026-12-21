package com.dat.dateca.domain.caderno;

import com.dat.dateca.shared.erro.RequisicaoInvalidaException;

public class CadernoInvalidoException extends RequisicaoInvalidaException {
    public CadernoInvalidoException(String message) {
        super(message);
    }
}
