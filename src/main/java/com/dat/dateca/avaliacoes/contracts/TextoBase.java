package com.dat.dateca.avaliacoes.contracts;

import java.util.UUID;

/** Texto compartilhado por um grupo de questões da mesma prova. */
public record TextoBase(UUID groupId, String text) {
}
