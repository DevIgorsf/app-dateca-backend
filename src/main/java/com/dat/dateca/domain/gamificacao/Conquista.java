package com.dat.dateca.domain.gamificacao;

import java.util.function.Predicate;

/**
 * Catálogo fixo de conquistas. O código ({@link #name()}) fica gravado no banco: renomear uma constante perde as
 * conquistas já desbloqueadas; para tirar uma do catálogo, apague as linhas dela numa migration.
 */
public enum Conquista {

    PRIMEIRA_QUESTAO("Primeiro passo", "Responda sua primeira questão.", "flag",
            e -> e.respondidas() >= 1),
    CEM_QUESTOES("Cem questões", "Responda 100 questões.", "looks_one",
            e -> e.respondidas() >= 100),
    QUINHENTAS_QUESTOES("Maratonista", "Responda 500 questões.", "directions_run",
            e -> e.respondidas() >= 500),
    SEQUENCIA_3("Embalado", "Estude 3 dias seguidos.", "local_fire_department",
            e -> e.sequencia().melhor() >= 3),
    SEQUENCIA_7("Uma semana inteira", "Estude 7 dias seguidos.", "whatshot",
            e -> e.sequencia().melhor() >= 7),
    SEQUENCIA_30("Hábito formado", "Estude 30 dias seguidos.", "workspace_premium",
            e -> e.sequencia().melhor() >= 30),
    PRIMEIRA_PROVA("Primeira prova", "Responda uma prova.", "assignment_turned_in",
            e -> e.provas() >= 1),
    PROVA_GABARITADA("Gabaritou", "Acerte todas as questões de uma prova com pelo menos 5 questões.", "verified",
            EstatisticasAluno::provaGabaritada),
    PRIMEIRO_SIMULADO("Treino em dia", "Finalize um simulado.", "timer",
            e -> e.simulados() >= 1),
    PRIMEIRA_REVISAO("De volta ao erro", "Faça uma revisão do caderno de erros.", "replay",
            e -> e.revisoes() >= 1),
    DEZ_DOMINADAS("Erro corrigido", "Tire 10 questões do caderno de erros acertando 4 vezes seguidas.", "task_alt",
            e -> e.dominadas() >= 10),
    META_SEMANAL("Meta batida", "Alcance sua meta semanal de questões.", "emoji_events",
            EstatisticasAluno::metaDaSemana);

    public static final long MINIMO_QUESTOES_GABARITO = 5;

    private final String titulo;
    private final String descricao;
    /** Nome do ícone do Material Icons. */
    private final String icone;
    private final Predicate<EstatisticasAluno> regra;

    Conquista(String titulo, String descricao, String icone, Predicate<EstatisticasAluno> regra) {
        this.titulo = titulo;
        this.descricao = descricao;
        this.icone = icone;
        this.regra = regra;
    }

    public boolean alcancada(EstatisticasAluno estatisticas) {
        return regra.test(estatisticas);
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getIcone() {
        return icone;
    }
}
