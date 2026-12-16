package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.prova.ProvaQuestao;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Regras puras de montagem do simulado. */
final class Simulados {

    static final int MAXIMO_QUESTOES = 50;
    static final int DURACAO_MAXIMA_MINUTOS = 300;

    private Simulados() {
    }

    static boolean combina(ProvaQuestao questao, String disciplina, String topico) {
        return (disciplina == null || disciplina.equals(questao.getProva().getDisciplina()))
                && (topico == null || topico.equals(DesempenhoQuestao.topicoDe(questao)));
    }

    /**
     * Agrupa as questões pela questão de origem: a mesma questão importada em várias provas vira um grupo só.
     * Questões escritas à mão formam um grupo cada.
     */
    static List<List<ProvaQuestao>> agruparPorOrigem(List<ProvaQuestao> questoes) {
        Map<UUID, List<ProvaQuestao>> grupos = new LinkedHashMap<>();
        for (ProvaQuestao questao : questoes) {
            UUID chave = questao.getOrigem() != null ? questao.getOrigem().getId() : questao.getId();
            grupos.computeIfAbsent(chave, k -> new ArrayList<>()).add(questao);
        }
        return new ArrayList<>(grupos.values());
    }

    /** Sorteia até {@code quantidade} grupos e uma questão de cada. */
    static List<UUID> sortear(List<ProvaQuestao> pool, int quantidade, Random random) {
        List<List<ProvaQuestao>> grupos = agruparPorOrigem(pool);
        Collections.shuffle(grupos, random);
        List<UUID> escolhidas = new ArrayList<>();
        for (List<ProvaQuestao> grupo : grupos.subList(0, Math.min(quantidade, grupos.size()))) {
            escolhidas.add(grupo.get(random.nextInt(grupo.size())).getId());
        }
        return escolhidas;
    }
}
