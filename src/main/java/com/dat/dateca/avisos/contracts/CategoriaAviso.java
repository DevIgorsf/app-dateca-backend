package com.dat.dateca.avisos.contracts;

/**
 * Os nomes são gravados com a notificação e lidos pelos fronts. As do aluno vão a perfis acadêmicos; as do painel, a
 * contas de professor, gestor e administração.
 */
public enum CategoriaAviso {
    PROVA_PUBLICADA,
    PROVA_AGENDADA,
    PROVA_INICIADA,
    PROVA_PRAZO,
    REVISAO_PUBLICADA,
    AMIGO_SUPEROU_PROVA,
    AMIGO_SUPEROU_SEMANA,
    PROVA_RETIRADA,
    DUELO_CONVITE,
    /** Aluno: um colega entrou ou saiu do grupo do plano de que ele é titular. */
    GRUPO_MEMBROS,
    /** Aluno: o titular tirou o aluno do grupo do plano. */
    GRUPO_REMOVIDO,
    /** Painel: um aluno entrou pelo convite na turma do professor. */
    ALUNO_ENTROU_NA_TURMA,
    /** Painel: chegaram respostas numa prova aplicada à turma do professor. */
    RESPOSTAS_NA_APLICACAO,
    /** Painel: um aluno denunciou uma prova. */
    DENUNCIA_DE_PROVA,
    /** Painel: um aluno sugeriu uma faculdade para o catálogo. */
    FACULDADE_SUGERIDA,
    /** Painel: uma pessoa aceitou o convite da instituição do gestor. */
    CONVITE_ACEITO
}
