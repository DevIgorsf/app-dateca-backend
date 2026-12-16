package com.dat.dateca.domain.question;

import java.util.UUID;

/**
 * Um aluno respondeu, no quiz aleatório, uma questão que veio de uma prova. Questões avulsas
 * ({@link QuestionMultipleChoice}) não geram o evento: não têm prova nem tópico.
 */
public record QuestaoQuizRespondidaEvent(UUID studentId, UUID provaQuestaoId, Character escolhida) {
}
