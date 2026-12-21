package com.dat.dateca.questoes.contracts;

import java.util.Collection;
import java.util.Map;

public interface QuestoesAvulsas {
    /** Omite os identificadores inexistentes. */
    Map<Long, QuestaoAvulsa> porId(Collection<Long> ids);
}
