package com.dat.dateca.domain.prova;

import java.util.UUID;

/**
 * Uma prova passou a estar publicada: criada já publicada, publicada depois de rascunho ou importada. Editar uma
 * prova que já estava publicada não publica o evento de novo.
 */
public record ProvaPublicadaEvent(UUID provaId) {
}
