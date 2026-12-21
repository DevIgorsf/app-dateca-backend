package com.dat.dateca.questoes.contracts;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Questões que pertencem a provas. Questões define o que precisa delas e Avaliações implementa. */
public interface QuestoesDeProva {
    /** @param aluno quem responde; nulo para professor ou administrador, que não têm provas a proteger */
    List<UUID> abertasAoQuiz(UUID aluno, LocalDateTime agora);

    Optional<QuestaoDeProva> abertaAoQuiz(UUID questao, UUID aluno, LocalDateTime agora);

    List<ImagemDeQuestao> imagens(UUID questao);

    /** Vazio se a questão não existir. */
    Optional<Boolean> respondidaPor(UUID questao, UUID aluno);

    Optional<QuestaoReutilizavel> paraReuso(UUID questao);
}
