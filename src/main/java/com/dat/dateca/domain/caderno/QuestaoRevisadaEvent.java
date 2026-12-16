package com.dat.dateca.domain.caderno;

import java.time.Instant;
import java.util.UUID;

public record QuestaoRevisadaEvent(UUID studentId, UUID provaQuestaoId, Character escolhida, Instant revisadaEm) {
}
