package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.ConflitoException;

public class IllegalFriendshipStateException extends ConflitoException {
    public IllegalFriendshipStateException(String message) {
        super(message);
    }
}
