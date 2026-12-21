package com.dat.dateca;

import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;

/** Conta autenticada equivalente a um usuário criado no teste, como a que o filtro HTTP entrega aos controllers. */
public final class Contas {
    private Contas() {
    }

    public static ContaAutenticada de(User usuario) {
        return new ContaAutenticada(usuario.getId(), Papel.valueOf(usuario.getRoles().name()));
    }
}
