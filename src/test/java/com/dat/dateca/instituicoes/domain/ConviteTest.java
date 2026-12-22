package com.dat.dateca.instituicoes.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class ConviteTest {
    private static final Instant ENVIO = Instant.parse("2026-12-22T15:00:00Z");

    private static Convite convite(Convite.Situacao situacao) {
        return new Convite(1, 2, PapelNaInstituicao.ALUNO, "ana@hospital.org", ENVIO, ENVIO.plus(Convite.PRAZO), situacao, null);
    }

    @Test
    void emailENormalizadoEConferido() {
        assertEquals("ana@hospital.org", Convite.email("  Ana@Hospital.ORG "));
        assertThrows(ConflitoInstitucional.class, () -> Convite.email("ana@hospital"));
        assertThrows(ConflitoInstitucional.class, () -> Convite.email("ana hospital.org"));
        assertThrows(ConflitoInstitucional.class, () -> Convite.email(null));
        assertThrows(ConflitoInstitucional.class, () -> Convite.email("a".repeat(250) + "@x.org"));
    }

    @Test
    void sohOPendenteNoPrazoReservaAVaga() {
        var pendente = convite(Convite.Situacao.PENDENTE);
        assertTrue(pendente.reserva(ENVIO.plusSeconds(60)));
        assertEquals(Convite.Estado.VENCIDO, pendente.estado(ENVIO.plus(Convite.PRAZO)));
        assertFalse(pendente.reserva(ENVIO.plus(Convite.PRAZO)));
        assertFalse(convite(Convite.Situacao.RECUSADO).reserva(ENVIO));
        assertFalse(convite(Convite.Situacao.CANCELADO).reserva(ENVIO));
        assertFalse(convite(Convite.Situacao.ACEITO).reserva(ENVIO));
        assertFalse(PapelNaInstituicao.GESTOR.ocupaVaga());
        assertEquals("ana@hospital.org como aluno", pendente.resumo());
    }
}
