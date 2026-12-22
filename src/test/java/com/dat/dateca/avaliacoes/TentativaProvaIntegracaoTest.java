package com.dat.dateca.avaliacoes;

import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.infra.config.ClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * AR4. Tentativa pela API, sem {@code @Transactional}: cada requisição confirma a própria transação. Os listeners
 * de ProvaRespondidaEvent gravam desempenho, caderno, pontos e avisos.
 */
@SpringBootTest
class TentativaProvaIntegracaoTest extends CenarioHttp {
    @Autowired ProvaService provas;
    @Autowired com.dat.dateca.domain.prova.ProvaRepository repositorio;

    @Test
    void doisEnviosSimultaneosDoMesmoAlunoGravamUmaSubmissao() throws Exception {
        var aluno = aluno();
        UUID prova = prova(aluno.perfil(), false, null);
        var inicio = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> envios = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                envios.add(executor.submit(() -> {
                    inicio.await();
                    return responder(prova, aluno.token()).getStatus();
                }));
            }
            inicio.countDown();
            var status = new ArrayList<Integer>();
            for (var envio : envios) status.add(envio.get());
            assertThat(status).containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(db.queryForObject("select count(*) from prova_submissao where prova_id=uuid_to_bin(?)",
                Long.class, prova.toString())).isOne();
        assertThat(db.queryForObject("select count(*) from prova_tentativa where prova_id=uuid_to_bin(?) "
                + "and finalizada_em is not null", Long.class, prova.toString())).isOne();
    }

    @Test
    void modoProvaGuardaANotaELiberaOGabaritoDepoisDoEncerramento() throws Exception {
        var aluno = aluno();
        UUID prova = prova(aluno.perfil(), true, LocalDate.now(ClockConfig.FUSO));

        var envio = responder(prova, aluno.token());
        assertThat(envio.getStatus()).isEqualTo(200);
        assertThat(envio.getContentAsString()).contains("\"gabaritoDisponivel\":false", "\"pontuacao\":null",
                "\"acertos\":null", "\"gabarito\":[]");
        assertThat(db.queryForObject("select pontuacao from prova_submissao where prova_id=uuid_to_bin(?)",
                Integer.class, prova.toString())).isEqualTo(PointsEnum.EASY.getKey());

        transacao.executeWithoutResult(s -> em.createQuery("update Prova p set p.dataEncerramento = :ontem where p.id = :id")
                .setParameter("ontem", LocalDate.now(ClockConfig.FUSO).minusDays(1)).setParameter("id", prova)
                .executeUpdate());

        var resultado = mvc.perform(autenticado(get("/prova/" + prova + "/resultado"), aluno.token()))
                .andReturn().getResponse();
        assertThat(resultado.getStatus()).isEqualTo(200);
        assertThat(resultado.getContentAsString()).contains("\"gabaritoDisponivel\":true",
                "\"pontuacao\":" + PointsEnum.EASY.getKey(), "\"acertos\":1", "\"correta\":true", "\"correta\":false");
    }

    @Test
    void somenteOAlunoQueRespondeuConsultaOResultado() throws Exception {
        var aluno = aluno();
        var outro = aluno();
        UUID prova = prova(aluno.perfil(), false, null);
        String professor = docente().token();

        var negado = responder(prova, professor);
        assertThat(negado.getStatus()).isEqualTo(403);
        assertThat(negado.getContentAsString()).contains("Apenas alunos podem responder provas");
        assertThat(mvc.perform(autenticado(post("/prova/" + prova + "/iniciar"), professor))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        assertThat(responder(prova, aluno.token()).getStatus()).isEqualTo(200);
        var alheio = mvc.perform(autenticado(get("/prova/" + prova + "/resultado"), outro.token()))
                .andReturn().getResponse();
        assertThat(alheio.getStatus()).isEqualTo(404);
        assertThat(alheio.getContentAsString()).contains("Você ainda não respondeu esta prova");
        assertThat(mvc.perform(autenticado(get("/prova/" + UUID.randomUUID() + "/resultado"), aluno.token()))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
    }

    private MockHttpServletResponse responder(UUID prova, String token) throws Exception {
        var questoes = db.queryForList("select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?) "
                + "order by ordem", String.class, prova.toString());
        String corpo = """
                {"respostas":[{"provaQuestaoId":"%s","respostaEscolhida":"A"},{"provaQuestaoId":"%s","respostaEscolhida":"B"}]}
                """.formatted(questoes.get(0), questoes.get(1));
        return mvc.perform(autenticado(post("/prova/" + prova + "/responder").contentType(MediaType.APPLICATION_JSON)
                .content(corpo), token)).andReturn().getResponse();
    }

    /** Prova de duas questões com gabarito A, aberta a todos, de antes das regras do desafio público. */
    private UUID prova(UUID respondente, boolean modoProva, LocalDate encerramento) {
        var criador = aluno();
        var questoes = List.of(new ProvaQuestaoForm("Q1", "a", "b", null, null, null, 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", null, null, null, 'A', null));
        var form = new ProvaForm("AR4 " + respondente, null, "Arquitetura", PointsEnum.EASY, null, questoes, null, null,
                encerramento, null, VisibilidadeProva.TODOS, null, null, modoProva);
        UUID id = transacao.execute(s -> repositorio.saveAndFlush(
                new com.dat.dateca.domain.prova.Prova(form, criador.perfil(), true)).getId());
        provasCriadas.add(id);
        return id;
    }
}
