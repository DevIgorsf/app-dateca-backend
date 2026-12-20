package com.dat.dateca.auditoria.contracts;

import java.time.Instant;

public record EventoRegistrado(EventoSuporte evento, Instant data) {}
