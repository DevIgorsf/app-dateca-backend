package com.dat.dateca.domain.question;

import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CalibracaoDificuldadeTest {

    @Test
    void semRespostasNaoTemTaxaNemCalibracao() {
        var calibracao = CalibracaoDificuldade.de(0, 0);

        assertThat(calibracao.taxaAcerto()).isNull();
        assertThat(calibracao.calibrada()).isNull();
        assertThat(calibracao.efetiva(PointsEnum.HARD)).isEqualTo(PointsEnum.HARD);
    }

    @Test
    void abaixoDoMinimoMostraATaxaMasMantemADeclarada() {
        var calibracao = CalibracaoDificuldade.de(CalibracaoDificuldade.MINIMO_RESPOSTAS - 1, 0);

        assertThat(calibracao.taxaAcerto()).isZero();
        assertThat(calibracao.calibrada()).isNull();
        assertThat(calibracao.efetiva(PointsEnum.EASY)).isEqualTo(PointsEnum.EASY);
    }

    @Test
    void classificaPelasFaixasDeAcertoIncluindoOsLimites() {
        assertThat(CalibracaoDificuldade.de(10, 7).calibrada()).isEqualTo(PointsEnum.EASY);
        assertThat(CalibracaoDificuldade.de(10, 6).calibrada()).isEqualTo(PointsEnum.REGULAR);
        assertThat(CalibracaoDificuldade.de(10, 3).calibrada()).isEqualTo(PointsEnum.REGULAR);
        assertThat(CalibracaoDificuldade.de(10, 2).calibrada()).isEqualTo(PointsEnum.HARD);
    }

    @Test
    void calibradaPrevaleceSobreADeclarada() {
        var calibracao = CalibracaoDificuldade.de(20, 19);

        assertThat(calibracao.taxaAcerto()).isEqualTo(0.95);
        assertThat(calibracao.efetiva(PointsEnum.HARD)).isEqualTo(PointsEnum.EASY);
    }
}
