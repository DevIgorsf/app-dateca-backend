package com.dat.dateca.auditoria.contracts;

import java.util.List;
import java.util.Optional;

public interface HistoricoSuporte {
    /** Grava na transação em curso, que é obrigatória. Uma falha deve reverter a ação registrada. */
    void registrar(EventoSuporte evento);

    /** Eventos mais recentes primeiro. */
    List<EventoRegistrado> recentes(long alvo, int limite);

    Optional<String> motivoDoUltimoBloqueio(long alvo);
}
