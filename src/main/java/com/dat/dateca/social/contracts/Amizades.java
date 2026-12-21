package com.dat.dateca.social.contracts;

import java.util.List;
import java.util.UUID;

public interface Amizades {
    /** Os dois perfis têm amizade aceita. */
    boolean amigos(UUID perfil, UUID outro);

    /** Perfis com amizade aceita. */
    List<UUID> amigosDe(UUID perfil);
}
