package com.dat.dateca.domain.simulado;

import java.time.Instant;

public record SimuladoRascunhoDTO(Instant rascunhoSalvoEm, Instant prazo, Instant agora) {
}
