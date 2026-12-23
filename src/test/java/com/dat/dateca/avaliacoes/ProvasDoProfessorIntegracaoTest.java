package com.dat.dateca.avaliacoes;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** P1. Cada professor encontra só as próprias provas, com turma, situação, versão e contagens. */
@SpringBootTest
class ProvasDoProfessorIntegracaoTest extends CenarioHttp {

    @Test
    void professorListaSoAsPropriasProvasComTurmaESituacao() throws Exception {
        var docenteA = docente();
        var docenteB = docente();
        var ana = aluno();
        UUID turma = turma(docenteA, ana);
        var banco = banco(docenteA);
        UUID prova = publicar(docenteA, turma, banco, ana);
        UUID provaB = publicar(docenteB, null, banco(docenteB), null);

        var questoes = db.queryForList("select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?) "
                + "order by ordem", String.class, prova.toString());
        String respostas = questoes.stream().map(q -> "{\"provaQuestaoId\":\"" + q + "\",\"respostaEscolhida\":\"A\"}")
                .collect(Collectors.joining(","));
        assertThat(chamar(json(post("/prova/" + prova + "/responder"), "{\"respostas\":[" + respostas + "]}"),
                ana.token()).getStatus()).isEqualTo(200);

        var lista = chamar(get("/prova/professor"), docenteA.token());
        assertThat(lista.getStatus()).isEqualTo(200);
        List<Map<String, Object>> itens = JsonPath.read(lista.getContentAsString(), "$[?(@.id == '" + prova + "')]");
        assertThat(itens).hasSize(1);
        var item = itens.getFirst();
        assertThat(item).containsEntry("titulo", "Prova da turma").containsEntry("tipo", "MONTADA")
                .containsEntry("versao", 1).containsEntry("situacao", "Ativo").containsEntry("visibilidade", "TURMA")
                .containsEntry("questoes", 3).containsEntry("entregas", 1).containsEntry("emAndamento", 0)
                .containsEntry("relatosAbertos", 0);
        assertThat(item.get("turma")).isEqualTo(Map.of("id", turma.toString(), "nome", "Turma P1"));
        assertThat(ids(lista, "$[*].id")).doesNotContain(provaB.toString());

        // O outro professor não vê a prova de A, e só professores usam a lista.
        assertThat(ids(chamar(get("/prova/professor"), docenteB.token()), "$[*].id"))
                .contains(provaB.toString()).doesNotContain(prova.toString());
        assertThat(chamar(get("/prova/professor"), ana.token()).getStatus()).isEqualTo(403);
    }

    @Test
    void professorDuplicaAPropriaProvaEOutroNaoObtemOConteudoPorUrl() throws Exception {
        var docenteA = docente();
        var docenteB = docente();
        var ana = aluno();
        UUID prova = publicar(docenteA, null, banco(docenteA), null);

        var composicao = chamar(get("/prova/professor/" + prova + "/composicao"), docenteA.token());
        assertThat(composicao.getStatus()).isEqualTo(200);
        String corpo = composicao.getContentAsString();
        assertThat(JsonPath.<String>read(corpo, "$.titulo")).isEqualTo("Prova pública");
        assertThat(JsonPath.<String>read(corpo, "$.dificuldade")).isEqualTo("Fácil");
        assertThat(JsonPath.<List<String>>read(corpo, "$.questoes[*].origem")).containsOnly("PROVA").hasSize(3);
        assertThat(JsonPath.<List<String>>read(corpo, "$.questoes[*].enunciado")).containsExactly("Q0", "Q1", "Q2");

        // Duplicar é publicar pelo montador as questões da composição, depois de revisar.
        String itens = JsonPath.<List<String>>read(corpo, "$.questoes[*].id").stream()
                .map(id -> "{\"origem\":\"PROVA\",\"id\":\"" + id + "\"}").collect(Collectors.joining(","));
        UUID copia = publicar(docenteA, null, itens, null);
        assertThat(copia).isNotEqualTo(prova);
        assertThat(ids(chamar(get("/prova/professor"), docenteA.token()), "$[*].id"))
                .contains(prova.toString(), copia.toString());

        // Outro professor não obtém composição, impressão, relatório nem editor da prova de A.
        for (String rota : List.of("/prova/professor/%s/composicao", "/prova/admin/%s/impressao",
                "/prova/admin/%s/relatorio", "/prova/admin/%s/edicao")) {
            assertThat(chamar(get(rota.formatted(prova)), docenteB.token()).getStatus()).as(rota).isEqualTo(403);
            assertThat(chamar(get(rota.formatted(prova)), ana.token()).getStatus()).as(rota).isEqualTo(403);
        }
        assertThat(chamar(get("/prova/admin/" + prova + "/impressao"), docenteA.token()).getStatus()).isEqualTo(200);
        assertThat(chamar(get("/prova/admin/" + prova + "/relatorio"), docenteA.token()).getStatus()).isEqualTo(200);
        // A prova montada não tem importação: o autor duplica em vez de editar.
        assertThat(chamar(get("/prova/admin/" + prova + "/edicao"), docenteA.token()).getStatus()).isEqualTo(409);
        assertThat(chamar(get("/prova/professor/" + UUID.randomUUID() + "/composicao"), docenteA.token()).getStatus())
                .isEqualTo(404);
    }

    private UUID turma(Docente docente, Aluno aluno) throws Exception {
        var criada = chamar(json(post("/turmas"), "{\"nome\":\"Turma P1\",\"disciplina\":\"Redes\",\"periodo\":\"2026/2\"}"),
                docente.token());
        assertThat(criada.getStatus()).isEqualTo(200);
        UUID id = UUID.fromString(JsonPath.read(criada.getContentAsString(), "$.id"));
        turmasCriadas.add(id);
        assertThat(chamar(json(post("/turmas/" + id + "/convite"), "{\"validade\":\"" + hoje() + "\"}"),
                docente.token()).getStatus()).isEqualTo(200);
        String convite = JsonPath.read(chamar(get("/turmas/" + id), docente.token()).getContentAsString(),
                "$.turma.convite");
        assertThat(chamar(json(post("/turmas/entrar"), "{\"codigo\":\"" + convite + "\"}"), aluno.token())
                .getStatus()).isEqualTo(200);
        return id;
    }

    /** Três questões num rascunho do docente, todas com gabarito A. */
    private String banco(Docente docente) {
        return transacao.execute(s -> {
            var form = new ProvaForm("Banco P1", null, "Redes", PointsEnum.EASY, null, IntStream.range(0, 3)
                    .mapToObj(i -> new ProvaQuestaoForm("Q" + i, "a", "b", null, null, null, 'A', null)).toList(),
                    null, null, null, null, VisibilidadeProva.TODOS, null);
            var prova = new Prova(form, UUID.randomUUID(), false);
            prova.registrarImportador(docente.conta());
            em.persist(prova);
            em.flush();
            provasCriadas.add(prova.getId());
            return prova.getQuestoes().stream().map(q -> "{\"origem\":\"PROVA\",\"id\":\"" + q.getId() + "\"}")
                    .collect(Collectors.joining(","));
        });
    }

    /** Aplica à turma, quando informada, ou publica para todos. */
    private UUID publicar(Docente docente, UUID turma, String questoes, Aluno aluno) throws Exception {
        String prova = """
                {"titulo":"%s","disciplina":"Redes","dificuldade":"Fácil","gabaritoAoFinal":false,
                "embaralharAlternativas":false,"questoes":[%s]}""".formatted(
                turma == null ? "Prova pública" : "Prova da turma", questoes);
        var resposta = turma == null ? chamar(json(post("/prova/montar"), prova), docente.token())
                : chamar(json(post("/turmas/" + turma + "/aplicacoes"),
                "{\"prova\":" + prova + ",\"destinatarios\":[\"" + aluno.perfil() + "\"]}"), docente.token());
        assertThat(resposta.getStatus()).as(resposta.getContentAsString()).isIn(200, 201);
        UUID id = UUID.fromString(JsonPath.read(resposta.getContentAsString(), "$.id"));
        provasCriadas.add(id);
        return id;
    }

    private MockHttpServletResponse chamar(MockHttpServletRequestBuilder pedido, String token) throws Exception {
        return mvc.perform(autenticado(pedido, token)).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder pedido, String corpo) {
        return pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private static List<String> ids(MockHttpServletResponse resposta, String caminho) throws Exception {
        assertThat(resposta.getStatus()).isEqualTo(200);
        return JsonPath.<List<Object>>read(resposta.getContentAsString(), caminho).stream().map(String::valueOf).toList();
    }

    private static LocalDate hoje() {
        return LocalDate.now(ClockConfig.FUSO);
    }
}
