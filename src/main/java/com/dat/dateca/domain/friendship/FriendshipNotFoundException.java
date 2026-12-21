package com.dat.dateca.domain.friendship;

import com.dat.dateca.shared.erro.NaoEncontradoException;

import java.util.UUID;

public class FriendshipNotFoundException extends NaoEncontradoException {
    public FriendshipNotFoundException(UUID id) {
        super("Amizade não encontrada: " + id);
    }
}
