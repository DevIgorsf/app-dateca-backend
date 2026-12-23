package com.dat.dateca.avisos.domain;

import java.util.Arrays;
import java.util.List;

/**
 * Assunto de um aviso. Diz quem o recebe (aluno ou painel), se a pessoa pode deixar de recebê-lo e se ele também vai ao
 * celular por Web Push. Os nomes são gravados com a notificação e lidos pelos dois fronts.
 */
public enum Categoria {
    PROVA_PUBLICADA(Publico.ALUNO, true, false, "Prova nova de amigos e da plataforma"),
    PROVA_AGENDADA(Publico.ALUNO, true, false, "Prova agendada"),
    PROVA_INICIADA(Publico.ALUNO, true, false, "Prova agendada que abriu"),
    PROVA_PRAZO(Publico.ALUNO, false, true, "Último dia de prova da turma"),
    REVISAO_PUBLICADA(Publico.ALUNO, false, false, "Revisão de prova da turma"),
    AMIGO_SUPEROU_PROVA(Publico.ALUNO, true, false, "Amigo passou você numa prova"),
    AMIGO_SUPEROU_SEMANA(Publico.ALUNO, true, false, "Amigo passou você na semana"),
    PROVA_RETIRADA(Publico.ALUNO, false, false, "Prova retirada pela administração"),
    DUELO_CONVITE(Publico.ALUNO, true, true, "Convite para duelo ao vivo"),
    GRUPO_MEMBROS(Publico.ALUNO, true, false, "Entradas e saídas no seu grupo do plano"),
    GRUPO_REMOVIDO(Publico.ALUNO, false, false, "Saída do grupo do plano"),
    ALUNO_ENTROU_NA_TURMA(Publico.PAINEL, true, false, "Aluno entrou na turma"),
    RESPOSTAS_NA_APLICACAO(Publico.PAINEL, true, false, "Respostas em prova aplicada"),
    DENUNCIA_DE_PROVA(Publico.PAINEL, false, false, "Denúncia de prova"),
    FACULDADE_SUGERIDA(Publico.PAINEL, true, false, "Faculdade sugerida por aluno"),
    CONVITE_ACEITO(Publico.PAINEL, true, false, "Convite da instituição aceito");

    /** Quem recebe: o aluno no aplicativo ou a conta do painel (professor, gestor e administração). */
    public enum Publico { ALUNO, PAINEL }

    private final Publico publico;
    private final boolean opcional;
    private final boolean push;
    private final String rotulo;

    Categoria(Publico publico, boolean opcional, boolean push, String rotulo) {
        this.publico = publico;
        this.opcional = opcional;
        this.push = push;
        this.rotulo = rotulo;
    }

    public Publico publico() {
        return publico;
    }

    /** Obrigatória quando falar dela atrasa uma tarefa da pessoa ou muda o acesso dela: prazo, revisão, prova retirada e saída do grupo. */
    public boolean opcional() {
        return opcional;
    }

    /** Também vai ao celular de quem ativou as notificações do aparelho. */
    public boolean push() {
        return push;
    }

    public String rotulo() {
        return rotulo;
    }

    public static List<Categoria> doPublico(Publico publico) {
        return Arrays.stream(values()).filter(c -> c.publico == publico).toList();
    }
}
