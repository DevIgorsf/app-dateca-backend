package com.dat.dateca.domain.prova;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Calcula o relatório de uma prova a partir das questões vigentes e das
 * submissões. Não acessa o banco, para ser testado isoladamente.
 */
public final class ProvaRelatorioCalculator {

    /** Abaixo disso os grupos de 27% teriam menos de um aluno e o índice não diz nada. */
    static final int MINIMO_PARA_DISCRIMINACAO = 5;
    private static final double FRACAO_GRUPOS = 0.27;
    private static final char[] LETRAS = {'A', 'B', 'C', 'D', 'E'};

    private ProvaRelatorioCalculator() {
    }

    public static ProvaRelatorioDTO calcular(UUID provaId, List<ProvaQuestao> questoes, List<ProvaSubmissao> submissoes) {
        int participantes = submissoes.size();
        int totalQuestoes = questoes.size();

        Set<UUID> idsVigentes = new HashSet<>();
        questoes.forEach(q -> idsVigentes.add(q.getId()));

        // Respostas indexadas por submissão, em maiúsculas, para comparação direta com o gabarito.
        List<Map<UUID, Character>> respostas = new ArrayList<>(participantes);
        int desatualizadas = 0;
        for (ProvaSubmissao submissao : submissoes) {
            Map<UUID, Character> porQuestao = new HashMap<>();
            boolean desatualizada = false;
            for (ProvaResposta resposta : submissao.getRespostas()) {
                if (resposta.getRespostaEscolhida() == null) {
                    continue;
                }
                if (!idsVigentes.contains(resposta.getProvaQuestaoId())) {
                    desatualizada = true;
                    continue;
                }
                porQuestao.put(resposta.getProvaQuestaoId(), Character.toUpperCase(resposta.getRespostaEscolhida()));
            }
            if (desatualizada) {
                desatualizadas++;
            }
            respostas.add(porQuestao);
        }

        List<Integer> acertosPorAluno = submissoes.stream().map(ProvaSubmissao::getAcertos).sorted().toList();

        // Grupos superior e inferior pelo total de acertos, para o índice de discriminação.
        List<Integer> ordemPorDesempenho = new ArrayList<>();
        for (int i = 0; i < participantes; i++) {
            ordemPorDesempenho.add(i);
        }
        ordemPorDesempenho.sort(Comparator.comparingInt((Integer i) -> submissoes.get(i).getAcertos()).reversed());
        int tamanhoGrupo = (int) Math.floor(participantes * FRACAO_GRUPOS);
        boolean calculaDiscriminacao = participantes >= MINIMO_PARA_DISCRIMINACAO && tamanhoGrupo > 0;
        List<Integer> grupoSuperior = calculaDiscriminacao ? ordemPorDesempenho.subList(0, tamanhoGrupo) : List.of();
        List<Integer> grupoInferior = calculaDiscriminacao
                ? ordemPorDesempenho.subList(participantes - tamanhoGrupo, participantes) : List.of();

        List<ProvaRelatorioDTO.Questao> relatorioQuestoes = new ArrayList<>(totalQuestoes);
        int numero = 1;
        for (ProvaQuestao questao : questoes) {
            Character gabarito = questao.getCorrectAnswer() == null ? null : Character.toUpperCase(questao.getCorrectAnswer());

            Map<Character, Integer> marcacoes = new LinkedHashMap<>();
            for (char letra : LETRAS) {
                if (questao.possuiAlternativa(letra)) {
                    marcacoes.put(letra, 0);
                }
            }
            int acertos = 0;
            int respondidas = 0;
            for (Map<UUID, Character> resposta : respostas) {
                Character escolhida = resposta.get(questao.getId());
                if (escolhida == null) {
                    continue;
                }
                respondidas++;
                marcacoes.merge(escolhida, 1, Integer::sum);
                if (escolhida.equals(gabarito)) {
                    acertos++;
                }
            }

            if (questao.isAnulada()) acertos = participantes;
            Character distrator = null;
            int maisMarcacoes = 0;
            List<ProvaRelatorioDTO.Alternativa> alternativas = new ArrayList<>();
            for (Map.Entry<Character, Integer> entrada : marcacoes.entrySet()) {
                boolean correta = entrada.getKey().equals(gabarito);
                alternativas.add(new ProvaRelatorioDTO.Alternativa(entrada.getKey(), entrada.getValue(), correta));
                if (!questao.isAnulada() && !correta && entrada.getValue() > maisMarcacoes) {
                    maisMarcacoes = entrada.getValue();
                    distrator = entrada.getKey();
                }
            }

            Double discriminacao = null;
            if (calculaDiscriminacao && gabarito != null) {
                long acertosSuperior = grupoSuperior.stream().filter(i -> gabarito.equals(respostas.get(i).get(questao.getId()))).count();
                long acertosInferior = grupoInferior.stream().filter(i -> gabarito.equals(respostas.get(i).get(questao.getId()))).count();
                discriminacao = arredondar((double) (acertosSuperior - acertosInferior) / tamanhoGrupo);
            }

            relatorioQuestoes.add(new ProvaRelatorioDTO.Questao(
                    questao.getId(),
                    numero++,
                    questao.getStatement(),
                    gabarito,
                    acertos,
                    questao.isAnulada() ? 0 : respondidas - acertos,
                    participantes - respondidas,
                    participantes == 0 ? null : arredondar((double) acertos / participantes),
                    discriminacao,
                    distrator,
                    alternativas
            ));
        }

        int[] alunosPorAcerto = new int[totalQuestoes + 1];
        for (int acerto : acertosPorAluno) {
            alunosPorAcerto[Math.clamp(acerto, 0, totalQuestoes)]++;
        }
        List<ProvaRelatorioDTO.Faixa> distribuicao = new ArrayList<>(totalQuestoes + 1);
        for (int acerto = 0; acerto <= totalQuestoes; acerto++) {
            distribuicao.add(new ProvaRelatorioDTO.Faixa(acerto, alunosPorAcerto[acerto]));
        }

        boolean semParticipantes = participantes == 0;
        double soma = acertosPorAluno.stream().mapToInt(Integer::intValue).sum();
        return new ProvaRelatorioDTO(
                provaId,
                totalQuestoes,
                participantes,
                semParticipantes ? null : arredondar(soma / participantes),
                semParticipantes ? null : mediana(acertosPorAluno),
                semParticipantes ? null : acertosPorAluno.getLast(),
                semParticipantes ? null : acertosPorAluno.getFirst(),
                semParticipantes || totalQuestoes == 0 ? null : arredondar(soma / ((double) participantes * totalQuestoes)),
                distribuicao,
                relatorioQuestoes,
                desatualizadas
        );
    }

    private static double mediana(List<Integer> ordenados) {
        int meio = ordenados.size() / 2;
        return ordenados.size() % 2 == 1
                ? ordenados.get(meio)
                : (ordenados.get(meio - 1) + ordenados.get(meio)) / 2.0;
    }

    private static double arredondar(double valor) {
        return Math.round(valor * 1000) / 1000.0;
    }
}
