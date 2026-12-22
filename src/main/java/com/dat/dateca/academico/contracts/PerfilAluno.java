package com.dat.dateca.academico.contracts;

import java.util.UUID;

public record PerfilAluno(UUID id, Long matricula, String nome, int pontos, boolean rankingOculto) {
}
