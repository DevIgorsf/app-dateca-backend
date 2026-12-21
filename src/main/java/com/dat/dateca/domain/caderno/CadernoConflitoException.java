package com.dat.dateca.domain.caderno;

import com.dat.dateca.shared.erro.ConflitoException;

public class CadernoConflitoException extends ConflitoException {
    public CadernoConflitoException(String message) {
        super(message);
    }
}
