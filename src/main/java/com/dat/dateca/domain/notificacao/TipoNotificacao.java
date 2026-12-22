package com.dat.dateca.domain.notificacao;

public enum TipoNotificacao {
    /** Prova publicada que já está aberta. */
    PROVA_PUBLICADA,
    /** Prova publicada que abre mais tarde. */
    PROVA_AGENDADA,
    /** Prova agendada que acabou de abrir. */
    PROVA_INICIADA,
    PROVA_PRAZO,
    REVISAO_PUBLICADA,
    /** Um amigo fez mais pontos que você numa prova. */
    AMIGO_SUPEROU_PROVA,
    /** Um amigo passou você no ranking semanal de acertos. */
    AMIGO_SUPEROU_SEMANA,
    /** A administração retirou uma prova do aluno depois de uma denúncia. */
    PROVA_RETIRADA,
    /** Um amigo chamou para um duelo ao vivo. */
    DUELO_CONVITE
}
