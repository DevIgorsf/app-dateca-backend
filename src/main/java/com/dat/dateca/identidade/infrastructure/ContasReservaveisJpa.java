package com.dat.dateca.identidade.infrastructure;

import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.application.ContasReservaveis;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
class ContasReservaveisJpa implements ContasReservaveis {
    private final EntityManager em;

    @Override
    public Optional<User> buscar(long id) {
        return Optional.ofNullable(em.find(User.class, id));
    }

    @Override
    public Optional<User> reservar(long id) {
        return Optional.ofNullable(em.find(User.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    @Override
    public void gravar() {
        em.flush();
    }
}
