package com.dat.dateca.domain.prova;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Leitura e correção das respostas de uma prova. As letras chegam na ordem exibida ao aluno e são convertidas
 * para a ordem original com {@link OrdemAlternativas}.
 */
public final class CorrecaoProva {

    public record Nota(List<ProvaResposta> respostas, int acertos, int pontuacao) {}

    private CorrecaoProva() {
    }

    /** Valida as respostas enviadas: questões da versão atual da prova e alternativas existentes. */
    public static Map<UUID, Character> ler(Prova prova, List<ProvaRespostaForm> respostas, UUID aluno) {
        Map<UUID, ProvaQuestao> questoes = new HashMap<>();
        prova.getQuestoes().forEach(q -> questoes.put(q.getId(), q));

        Map<UUID, Character> respostasPorQuestao = new HashMap<>();
        for (ProvaRespostaForm resposta : respostas) {
            if (respostasPorQuestao.put(resposta.provaQuestaoId(), resposta.respostaEscolhida()) != null) {
                throw new ProvaInvalidaException("Questão repetida nas respostas");
            }
            ProvaQuestao questao = questoes.get(resposta.provaQuestaoId());
            if (questao == null) {
                throw new ProvaConflitoException("A prova foi atualizada. Reabra a prova antes de responder.");
            }
            Character original = OrdemAlternativas.de(questao, aluno).original(resposta.respostaEscolhida());
            if (original == null || !questao.possuiAlternativa(original)) {
                throw new ProvaInvalidaException("Selecione uma alternativa válida para cada questão");
            }
        }
        return respostasPorQuestao;
    }

    /** O rascunho já foi validado ao salvar; descarta só o que a edição da prova tornou inválido. */
    public static Map<UUID, Character> validasDoRascunho(Prova prova, ProvaTentativa tentativa) {
        Map<UUID, Character> rascunho = tentativa.rascunhoPorQuestao();
        Map<UUID, Character> validas = new HashMap<>();
        for (ProvaQuestao questao : prova.getQuestoes()) {
            Character letra = rascunho.get(questao.getId());
            Character original = OrdemAlternativas.de(questao, tentativa.getStudentId()).original(letra);
            if (original != null && questao.possuiAlternativa(original)) {
                validas.put(questao.getId(), letra);
            }
        }
        return validas;
    }

    /** Converte letras originais para a ordem que o aluno veria, a entrada de {@link #corrigir}. */
    public static Map<UUID, Character> exibidas(Prova prova, UUID aluno, Map<UUID, Character> originais) {
        Map<UUID, Character> exibidas = new HashMap<>();
        for (ProvaQuestao questao : prova.getQuestoes()) {
            Character letra = OrdemAlternativas.de(questao, aluno).exibida(originais.get(questao.getId()));
            if (letra != null) exibidas.put(questao.getId(), letra);
        }
        return exibidas;
    }

    /** Questão em branco não pontua. A pontuação é o número de acertos vezes o peso da dificuldade. */
    public static Nota corrigir(Prova prova, UUID aluno, Map<UUID, Character> exibidas) {
        List<ProvaResposta> respostas = new ArrayList<>();
        int acertos = 0;
        for (ProvaQuestao questao : prova.getQuestoes()) {
            Character escolhida = OrdemAlternativas.de(questao, aluno).original(exibidas.get(questao.getId()));
            if (questao.acertou(escolhida)) {
                acertos++;
            }
            if (escolhida != null) {
                respostas.add(new ProvaResposta(questao.getId(), escolhida));
            }
        }
        return new Nota(respostas, acertos, acertos * prova.pesoPorAcerto());
    }
}
