package com.dat.dateca.social.infrastructure;

import java.util.List;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.friendship.FriendshipStatus;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class AmizadesJpa implements Amizades {
    private final FriendshipRepository amizades;

    @Override
    public boolean amigos(UUID perfil, UUID outro) {
        return perfil != null && outro != null && amizades.findBetween(perfil, outro)
                .map(f -> f.getStatus() == FriendshipStatus.ACCEPTED).orElse(false);
    }

    @Override
    public List<UUID> amigosDe(UUID perfil) {
        return amizades.findFriendIds(perfil, FriendshipStatus.ACCEPTED);
    }
}
