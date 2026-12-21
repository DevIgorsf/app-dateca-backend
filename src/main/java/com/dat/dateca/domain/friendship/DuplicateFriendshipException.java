package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.ConflitoException;

public class DuplicateFriendshipException extends ConflitoException {
    public DuplicateFriendshipException(String message) {
        super(message);
    }
}
