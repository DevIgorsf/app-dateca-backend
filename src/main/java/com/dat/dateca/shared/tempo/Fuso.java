package com.dat.dateca.shared.tempo;

import java.time.ZoneId;

/** Fuso dos alunos, usado para datas de calendário como abertura e encerramento de provas. */
public final class Fuso {
    public static final ZoneId ALUNOS = ZoneId.of("America/Sao_Paulo");

    private Fuso() {
    }
}
