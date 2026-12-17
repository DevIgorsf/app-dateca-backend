package com.dat.dateca.domain.prova;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Resultado de uma prova respondida.
 *
 * <p>No modo prova, antes do encerramento, {@code pontuacao} e {@code acertos} vêm nulos e {@code gabarito}
 * vem vazio; {@code gabaritoLiberadoEm} diz quando consultar de novo em {@code GET /prova/{id}/resultado}.
 *
 * @param envioAutomatico o tempo acabou e o servidor enviou as respostas salvas durante a prova
 */
public record ProvaResultadoDTO(
        Integer pontuacao,
        int totalQuestoes,
        Integer acertos,
        List<ProvaResultadoItemDTO> gabarito,
        boolean gabaritoDisponivel,
        LocalDateTime gabaritoLiberadoEm,
        boolean envioAutomatico
) {

    public static ProvaResultadoDTO de(Prova prova, ProvaSubmissao submissao, boolean envioAutomatico, Clock clock) {
        int total = prova.getQuestoes().size();
        if (!prova.isGabaritoDisponivel(clock)) {
            return new ProvaResultadoDTO(null, total, null, List.of(), false, prova.getGabaritoLiberadoEm(),
                    envioAutomatico);
        }

        Map<UUID, Character> escolhas = new HashMap<>();
        submissao.getRespostas().forEach(r -> escolhas.put(r.getProvaQuestaoId(), r.getRespostaEscolhida()));

        List<ProvaResultadoItemDTO> gabarito = prova.getQuestoes().stream()
                .map(q -> {
                    Character escolhida = escolhas.get(q.getId());
                    var ordem = OrdemAlternativas.de(q, submissao.getStudentId());
                    return new ProvaResultadoItemDTO(q.getId(), ordem.exibida(q.getCorrectAnswer()),
                            ordem.exibida(escolhida), q.acertou(escolhida),
                            q.getComment());
                })
                .toList();

        return new ProvaResultadoDTO(submissao.getPontuacao(), total, submissao.getAcertos(), gabarito, true,
                prova.getGabaritoLiberadoEm(), envioAutomatico);
    }
}
