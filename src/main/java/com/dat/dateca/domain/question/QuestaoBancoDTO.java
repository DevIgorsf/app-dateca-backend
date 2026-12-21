package com.dat.dateca.domain.question;

import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import java.util.UUID;

/**
 * Linha do banco de questões do painel: questões avulsas e questões de provas, com a dificuldade declarada e a
 * medida pelo histórico de acertos. As dificuldades vêm pela descrição ("Fácil", "Médio", "Difícil").
 */
public record QuestaoBancoDTO(
        String id,
        OrigemQuestao origem,
        int numero,
        UUID provaId,
        String tituloProva,
        String enunciado,
        String materia,
        String dificuldadeDeclarada,
        String dificuldadeCalibrada,
        /** A calibrada quando há respostas suficientes; senão a declarada. É a usada no filtro. */
        String dificuldadeEfetiva,
        long respostas,
        long acertos,
        Double taxaAcerto, BancoEditorialService.Ficha ficha, long pendencias, boolean editavel,
        /** Do banco mantido pela administração. */
        boolean oficial
) {

    public QuestaoBancoDTO(String id, OrigemQuestao origem, int numero, UUID provaId, String tituloProva, String enunciado,
                           String materia, PointsEnum declarada, CalibracaoDificuldade calibracao,
                           BancoEditorialService.Ficha ficha, long pendencias, boolean editavel, boolean oficial) {
        this(id, origem, numero, provaId, tituloProva, enunciado, materia,
                descricao(declarada),
                descricao(calibracao.calibrada()),
                descricao(calibracao.efetiva(declarada)),
                calibracao.respostas(),
                calibracao.acertos(),
                calibracao.taxaAcerto(), ficha, pendencias, editavel, oficial);
    }

    private static String descricao(PointsEnum dificuldade) {
        return dificuldade == null ? null : dificuldade.getDescription();
    }
}
