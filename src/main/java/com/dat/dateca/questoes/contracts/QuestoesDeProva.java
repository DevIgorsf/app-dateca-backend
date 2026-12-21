package com.dat.dateca.questoes.contracts;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Questões que pertencem a provas. Questões define o que precisa delas e Avaliações implementa. */
public interface QuestoesDeProva {
    List<UUID> abertasAoQuiz(LocalDateTime agora);

    Optional<QuestaoDeProva> abertaAoQuiz(UUID questao, LocalDateTime agora);

    List<ImagemDeQuestao> imagens(UUID questao);

    /** Vazio se a questão não existir. */
    Optional<Boolean> respondidaPor(UUID questao, UUID aluno);

    Optional<QuestaoReutilizavel> paraReuso(UUID questao);
}
