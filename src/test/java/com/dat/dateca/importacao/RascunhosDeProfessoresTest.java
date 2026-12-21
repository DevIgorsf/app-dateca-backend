package com.dat.dateca.importacao;

import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.infra.security.TokenService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** A importação é da administração. Os rascunhos que professores já tinham recebem um destino sem perder o autor. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class RascunhosDeProfessoresTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired ImportJobApplicationService importacao;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager em;

    private final String marca = "R" + UUID.randomUUID().toString().replace("-", "");
    private MockMvc mvc;
    private User admin;
    private User professor;
    private String job;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        professor = conta(RoleEnum.PROFESSOR);
        job = importacao.createDraft(marca, null, professor.getId()).importJobId().toString();
    }

    private User conta(RoleEnum papel) {
        var conta = new User(null, UUID.randomUUID().toString(), "hash", papel);
        em.persist(conta);
        return conta;
    }

    private String pedir(User conta, int esperado, HttpMethod metodo, String rota, String corpo) throws Exception {
        em.flush();
        em.clear();
        var pedido = request(metodo, rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        var resposta = mvc.perform(pedido).andReturn().getResponse();
        String texto = resposta.getContentAsString(StandardCharsets.UTF_8);
        assertThat(resposta.getStatus()).as(rota + " " + texto).isEqualTo(esperado);
        em.flush();
        return texto;
    }

    private String decidir(int esperado, String destino, boolean autorizado) throws Exception {
        return pedir(admin, esperado, HttpMethod.PUT, "/importacao/professores/" + job,
                "{\"destino\":\"%s\",\"autorizado\":%s,\"observacao\":\" Combinado \"}".formatted(destino, autorizado));
    }

    private void corrigir() throws Exception {
        pedir(admin, 200, HttpMethod.PUT, "/importacao/provas/" + job + "/rascunho", """
                {"title":"%s","questions":[{"number":1,"statement":"%s","annulled":false,"needsReview":false,
                 "correctAlternativeLabel":"A","alternatives":[{"label":"A","text":"Sim"},{"label":"B","text":"Não"}]}]}""".formatted(marca, marca));
    }

    private Map<String, Object> pendente() throws Exception {
        List<Map<String, Object>> lista = JsonPath.read(pedir(admin, 200, HttpMethod.GET, "/importacao/professores", null),
                "$[?(@.id=='" + job + "')]");
        return lista.isEmpty() ? null : lista.getFirst();
    }

    private Map<String, Object> doProfessor() throws Exception {
        List<Map<String, Object>> lista = JsonPath.read(pedir(professor, 200, HttpMethod.GET, "/importacao/meus-rascunhos", null), "$");
        assertThat(lista).hasSize(1);
        return lista.getFirst();
    }

    private List<Boolean> busca(User conta) throws Exception {
        return JsonPath.read(pedir(conta, 200, HttpMethod.GET, "/questao/banco?busca=" + marca, null), "$.content[*].oficial");
    }

    @Test
    void devolveComoProvaPropriaSemOferecerAosAlunos() throws Exception {
        assertThat(pendente()).containsEntry("titulo", marca).containsEntry("autor", professor.getLogin()).containsEntry("papel", "PROFESSOR")
                .containsEntry("impedimento", "A prova precisa ter ao menos uma questão para ser publicada");
        decidir(400, "DEVOLVER", false);
        corrigir();
        assertThat(pendente()).containsEntry("impedimento", null).containsEntry("questoes", 1);
        // Publicar pela estação tornaria a prova oficial sem a autorização do professor.
        pedir(admin, 409, HttpMethod.POST, "/importacao/provas/" + job + "/publicar", "{\"paraAlunos\":true}");
        pedir(admin, 409, HttpMethod.DELETE, "/importacao/provas/" + job, null);
        assertThat(doProfessor()).containsEntry("situacao", "EM_ANALISE");

        var aluno = conta(RoleEnum.STUDENT);
        var perfil = new Student(null, 850000001L, "Aluno", null, null, 1, 0);
        perfil.vincular(aluno.getId());
        em.persist(perfil);
        decidir(204, "DEVOLVER", false);

        assertThat(pendente()).isNull();
        assertThat(doProfessor()).containsEntry("situacao", "DEVOLVIDO").containsEntry("observacao", "Combinado");
        assertThat(busca(professor)).containsExactly(false);
        assertThat(busca(conta(RoleEnum.PROFESSOR))).isEmpty();
        assertThat(pedir(aluno, 200, HttpMethod.GET, "/prova/publicas", null)).doesNotContain(marca);
        String prova = db.queryForObject("select bin_to_uuid(id) from prova where titulo=?", String.class, marca);
        pedir(aluno, 403, HttpMethod.GET, "/prova/" + prova + "/questoes/aluno", null);
        decidir(409, "DESCARTAR", false);
    }

    @Test
    void oBancoOficialExigeAutorizacaoERevisaoDaAdministracao() throws Exception {
        assertThat(decidir(400, "OFICIAL", false)).contains("autorizou");
        assertThat(pendente()).isNotNull();
        decidir(204, "OFICIAL", true);
        assertThat(pendente()).isNull();
        assertThat(doProfessor()).containsEntry("situacao", "EM_REVISAO");
        assertThat(pedir(admin, 200, HttpMethod.GET, "/importacao/provas", null)).contains(job);

        corrigir();
        pedir(admin, 200, HttpMethod.POST, "/importacao/provas/" + job + "/publicar", "{\"paraAlunos\":true}");
        assertThat(doProfessor()).containsEntry("situacao", "PUBLICADO");
        assertThat(busca(professor)).containsExactly(true);
        decidir(409, "DEVOLVER", false);
        assertThat(db.queryForMap("select professor_id, decidido_por, destino from import_jobs where id=uuid_to_bin(?)", job))
                .containsEntry("professor_id", professor.getId()).containsEntry("decidido_por", admin.getId()).containsEntry("destino", "OFICIAL");
    }

    @Test
    void descartarAvisaOProfessorEFechaORascunho() throws Exception {
        decidir(204, "DESCARTAR", false);
        assertThat(pendente()).isNull();
        assertThat(doProfessor()).containsEntry("situacao", "DESCARTADO").containsEntry("observacao", "Combinado");
        pedir(admin, 404, HttpMethod.GET, "/importacao/provas/" + job + "/rascunho", null);
        decidir(409, "OFICIAL", true);
    }

    @Test
    void rascunhoDeAlunoNaoVoltaComoBancoProprio() throws Exception {
        job = importacao.createDraft(marca, null, conta(RoleEnum.STUDENT).getId()).importJobId().toString();
        assertThat(pendente()).containsEntry("papel", "STUDENT");
        corrigir();
        assertThat(decidir(409, "DEVOLVER", false)).contains("conta de professor");
        decidir(204, "DESCARTAR", false);
    }

    @Test
    void naoAlcancaRascunhoDeOutroAdministrador() throws Exception {
        job = importacao.createDraft(marca, null, conta(RoleEnum.ADMIN).getId()).importJobId().toString();
        assertThat(pendente()).isNull();
        pedir(admin, 404, HttpMethod.GET, "/importacao/provas/" + job + "/rascunho", null);
        decidir(404, "DESCARTAR", false);
    }
}
