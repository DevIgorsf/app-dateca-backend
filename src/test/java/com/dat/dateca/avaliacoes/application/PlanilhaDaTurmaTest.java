package com.dat.dateca.avaliacoes.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlanilhaDaTurmaTest {
    @Test
    void celulaNaoViraFormulaEProtegeSeparadorEAspas() {
        assertThat(PlanilhaDaTurma.celula("=HYPERLINK(1)")).isEqualTo("'=HYPERLINK(1)");
        assertThat(PlanilhaDaTurma.celula("-2")).isEqualTo("'-2");
        assertThat(PlanilhaDaTurma.celula("Ana; \"Bia\"")).isEqualTo("\"Ana; \"\"Bia\"\"\"");
        assertThat(PlanilhaDaTurma.celula(null)).isEmpty();
    }
}
