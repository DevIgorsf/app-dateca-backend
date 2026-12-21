package com.dat.dateca.social.contracts;

import java.util.UUID;

public interface Amizades {
    /** Os dois perfis têm amizade aceita. */
    boolean amigos(UUID perfil, UUID outro);
}
