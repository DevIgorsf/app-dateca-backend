package com.dat.dateca.identidade.contracts;

import java.util.List;

/** Contas de um papel, para quem precisa falar com todas elas, como os avisos à administração. */
public interface ContasPorPapel {
    List<Long> contas(Papel papel);
}
