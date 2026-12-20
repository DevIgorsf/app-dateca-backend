package com.dat.dateca.operacao;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.*;
import java.util.UUID;

import static com.dat.dateca.operacao.Operacao.*;
import static org.assertj.core.api.Assertions.assertThat;

class OperacaoTest {
    @Test
    void distingueAusenciaDeDadosRejeicaoAbandonoEP95() {
        var op=new Operacao(Clock.systemUTC(),null,new MockEnvironment());
        assertThat(op.painel(15,App.COBRANCA).aplicacoes().getFirst().ultima()).isNull();
        var id=UUID.randomUUID();
        for(int n=1;n<=20;n++) op.receber(new Sinal(App.ALUNO,Etapa.ENVIO,Estado.SUCESSO,id,UUID.randomUUID(),n,"1.0.0"));
        for(var estado:new Estado[]{Estado.INICIO,Estado.ABANDONO,Estado.REJEICAO,Estado.FALHA})
            op.receber(new Sinal(App.ALUNO,Etapa.ENVIO,estado,id,UUID.randomUUID(),500,"1.0.0"));
        var painel=op.painel(15,App.ALUNO);
        var linha=painel.aplicacoes().getFirst().linhas().getFirst();
        assertThat(linha.p95()).isEqualTo(500);
        assertThat(linha.sucessos()).isEqualTo(20);
        assertThat(linha.abandonos()).isOne();
        assertThat(linha.rejeicoes()).isOne();
        assertThat(linha.falhas()).isOne();
        assertThat(painel.recentes()).hasSize(3).allMatch(a->a.operacao().equals(id));
    }

    @Test
    void alertaNaSegundaFalhaEResetaAposRecuperar() {
        var env=new MockEnvironment();
        var op=new Operacao(Clock.systemUTC(),null,env);
        var registro=new SimpleMeterRegistry();
        var sondas=new Sondas(op,env,registro);
        for(int n=0;n<2;n++) sondas.medir(App.PROFESSOR,"Equipe","Conferir",()->{throw new IllegalStateException();});
        assertThat(op.painel(60,App.PROFESSOR).sondas().getFirst().falhasSeguidas()).isEqualTo(2);
        sondas.medir(App.PROFESSOR,"Equipe","Conferir",()->{});
        assertThat(registro.get("dateca.sonda.falhas").gauge().value()).isZero();
    }
}
