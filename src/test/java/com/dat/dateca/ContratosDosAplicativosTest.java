package com.dat.dateca;

import com.dat.dateca.acesso.api.PilotoController;
import com.dat.dateca.acesso.application.AcompanhamentoDoPiloto;
import com.dat.dateca.acesso.application.GestaoDeAcessos;
import com.dat.dateca.acesso.application.GruposDoPlano;
import com.dat.dateca.acesso.application.RegistroPiloto;
import com.dat.dateca.acesso.domain.Direitos;
import com.dat.dateca.acesso.domain.Janela;
import com.dat.dateca.acesso.domain.Modo;
import com.dat.dateca.domain.desempenho.EvolucaoDTO;
import com.dat.dateca.domain.prova.ProvaRankingDTO;
import com.dat.dateca.infra.security.DadosTokenJWT;
import com.dat.dateca.operacao.Operacao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Campos e valores que o painel e o aplicativo do aluno leem ou enviam em comum. Os aplicativos têm entregas
 * separadas: ao mudar algo aqui, os dois precisam aceitar o formato novo antes de o antigo sair (ADR 0005).
 */
class ContratosDosAplicativosTest {

    @Test
    void sessao() {
        assertThat(campos(DadosTokenJWT.class)).containsExactlyInAnyOrder("token", "refreshToken");
    }

    @Test
    void telemetria() {
        assertThat(campos(Operacao.Sinal.class)).containsExactlyInAnyOrder(
                "app", "etapa", "estado", "operacao", "requisicao", "ms", "versao");
        assertThat(nomes(Operacao.App.values())).contains("PROFESSOR", "ALUNO");
        assertThat(nomes(Operacao.Estado.values())).contains("INICIO", "SUCESSO", "FALHA", "REJEICAO", "ABANDONO");
        assertThat(nomes(Operacao.Etapa.values())).as("comuns")
                .contains("CARREGAMENTO", "JAVASCRIPT", "NAVEGACAO", "LOGIN", "REQUISICAO");
        assertThat(nomes(Operacao.Etapa.values())).as("painel")
                .contains("RASCUNHO", "ARQUIVO", "PUBLICACAO", "RELATORIO");
        assertThat(nomes(Operacao.Etapa.values())).as("aluno")
                .contains("INICIO", "SALVAMENTO", "RETOMADA", "ENVIO", "RESULTADO");
    }

    @Test
    void desempenho() {
        assertThat(campos(EvolucaoDTO.class))
                .contains("semanaInicial", "semanaFinal", "totais", "topicos", "pontosFracos");
        assertThat(campos(EvolucaoDTO.Totais.class)).contains("respondidas", "acertos", "taxa");
        assertThat(campos(EvolucaoDTO.Topico.class)).contains(
                "topico", "total", "acertos", "taxa", "alunos", "tendencia", "variacao", "semanas");
        assertThat(campos(EvolucaoDTO.Semana.class)).contains("inicio", "total", "acertos", "taxa");
        assertThat(campos(EvolucaoDTO.PontoFraco.class)).contains("topico", "total", "taxa", "tendencia");
        assertThat(nomes(EvolucaoDTO.Tendencia.values()))
                .containsExactlyInAnyOrder("SUBINDO", "ESTAVEL", "CAINDO", "INSUFICIENTE");
    }

    @Test
    void acesso() {
        assertThat(campos(GestaoDeAcessos.Diagnostico.class)).contains(
                "conta", "publico", "observacao", "recursos", "segmentos", "concessoes");
        assertThat(campos(GestaoDeAcessos.RecursoDaConta.class)).contains(
                "recurso", "rotulo", "janela", "modo", "limite", "consumo", "renovaEm", "origem", "excedido");
        assertThat(campos(Direitos.Origem.class)).contains("nome", "tipo", "fim");
        assertThat(campos(GestaoDeAcessos.SegmentoDaConta.class)).contains("id", "nome", "origens");
        assertThat(campos(GestaoDeAcessos.ConcessaoItem.class)).contains("id", "nomePlano", "tipo", "situacao", "inicio", "fim");
        assertThat(nomes(Modo.values())).containsExactlyInAnyOrder("LIVRE", "LIMITADO", "BLOQUEADO");
        assertThat(nomes(Janela.values())).containsExactlyInAnyOrder("DIA", "MES", "TOTAL");
        assertThat(nomes(Direitos.TipoOrigem.values())).containsExactlyInAnyOrder("GRATUITO", "LEGADO", "MANUAL", "INSTITUICAO", "GRUPO");
        assertThat(campos(GruposDoPlano.VisaoDoGrupo.class)).contains(
                "posicao", "titular", "planos", "vigente", "fim", "codigo", "pessoas", "maximo", "integrantes");
        assertThat(campos(GruposDoPlano.Integrante.class)).contains("conta", "nome", "titular", "entrouEm");
        assertThat(campos(GruposDoPlano.Convite.class)).contains("titular", "planos", "vigente", "pessoas", "maximo");
    }

    /** Cartão da pesquisa do piloto no início do aplicativo do aluno. */
    @Test
    void pesquisaDoPiloto() {
        assertThat(campos(AcompanhamentoDoPiloto.Pesquisa.class)).contains("pendente", "faixas");
        assertThat(campos(RegistroPiloto.Faixa.class)).contains("id", "ordem", "rotulo");
        assertThat(campos(PilotoController.Resposta.class)).contains("faixa", "comentario");
    }

    @Test
    void provas() {
        assertThat(campos(ProvaRankingDTO.class)).contains(
                "posicao", "studentId", "nomeAluno", "pontuacao", "acertos", "respondidoEm");
        assertThat(Arrays.stream(PointsEnum.values()).map(PointsEnum::getDescription))
                .containsExactlyInAnyOrder("Fácil", "Médio", "Difícil");
    }

    /** O painel projeta a aula e o aplicativo do aluno responde: os dois leem a mesma questão e o mesmo placar. */
    @Test
    void aulaAoVivo() {
        assertThat(nomes(com.dat.dateca.avaliacoes.application.RegistroAoVivo.Fase.values()))
                .containsExactly("PERGUNTA", "RESULTADO", "ENCERRADA");
        assertThat(campos(com.dat.dateca.avaliacoes.application.AulaAoVivo.Questao.class))
                .containsExactly("id", "numero", "enunciado", "imagens", "alternativas");
        assertThat(campos(com.dat.dateca.avaliacoes.application.AulaAoVivo.Alternativa.class))
                .containsExactly("letra", "texto", "imagens", "marcacoes", "correta");
        assertThat(campos(com.dat.dateca.avaliacoes.application.AulaAoVivo.Colocacao.class))
                .containsExactly("posicao", "nome", "pontos", "acertos", "voce");
    }

    /** O painel define a meta coletiva e o aplicativo a mostra na liga: os dois leem o mesmo formato. */
    @Test
    void metaDaTurma() {
        assertThat(campos(com.dat.dateca.gamificacao.application.MetaDaTurma.Meta.class))
                .containsExactly("questoes", "definida", "feitas", "alunos", "semanaInicio", "semanaFim");
    }

    private static String[] campos(Class<? extends Record> tipo) {
        return Arrays.stream(tipo.getRecordComponents()).map(RecordComponent::getName).toArray(String[]::new);
    }

    private static String[] nomes(Enum<?>[] valores) {
        return Arrays.stream(valores).map(Enum::name).toArray(String[]::new);
    }
}
