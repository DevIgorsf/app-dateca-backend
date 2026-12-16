package com.dat.dateca.domain.prova;

import java.time.Instant;
import java.util.List;

/**
 * Estado da tentativa. O cronômetro do navegador usa {@code prazo - agora}, ambos do relógio do servidor,
 * para não depender do relógio do aluno.
 *
 * @param prazo     fim do tempo; nulo quando a prova não tem duração
 * @param respostas rascunho salvo durante a prova
 */
public record ProvaTentativaDTO(
        Instant iniciadoEm,
        Instant prazo,
        Instant agora,
        long toleranciaSegundos,
        List<ProvaRespostaForm> respostas,
        Instant rascunhoSalvoEm
) {
    public ProvaTentativaDTO(ProvaTentativa tentativa, Instant agora) {
        this(
                tentativa.getIniciadoEm(),
                tentativa.getPrazo(),
                agora,
                PrazoResposta.TOLERANCIA.toSeconds(),
                tentativa.getRascunho().stream()
                        .map(r -> new ProvaRespostaForm(r.getProvaQuestaoId(), r.getRespostaEscolhida()))
                        .toList(),
                tentativa.getRascunhoSalvoEm()
        );
    }
}
