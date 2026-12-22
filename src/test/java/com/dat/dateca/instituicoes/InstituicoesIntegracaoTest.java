package com.dat.dateca.instituicoes;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.infra.security.TokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Instituições e contratos cadastrados pela administração (M6, I1). Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class InstituicoesIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate db;

    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
    private MockMvc mvc;
    private User admin;
    private String nome;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        nome = "Hospital Escola " + UUID.randomUUID().toString().substring(0, 8);
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, "/instituicoes" + rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private static String contrato(LocalDate inicio, LocalDate fim, int professores, int alunos, long... segmentos) {
        var lista = new StringBuilder();
        for (long s : segmentos) lista.append(lista.isEmpty() ? "" : ",").append(s);
        return """
                {"inicio":"%s","fim":"%s","vagasProfessor":%d,"vagasAluno":%d,"segmentos":[%s],"observacao":"Proposta 12"}
                """.formatted(inicio, fim, professores, alunos, lista);
    }

    private long criar() throws Exception {
        var corpo = pedir(admin, HttpMethod.POST, "", "{\"nome\":\"" + nome + "\",\"documento\":\"11.222.333/0001-81\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.instituicao.documento").value("11222333000181"))
                .andExpect(jsonPath("$.instituicao.situacao").value("ATIVA"))
                .andExpect(jsonPath("$.historico[0].acao").value("CRIAR"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return ((Number) JsonPath.read(corpo, "$.instituicao.id")).longValue();
    }

    @Test
    void contratoTemPeriodoVagasESegmentosSemSobreposicao() throws Exception {
        long id = criar();
        pedir(admin, HttpMethod.POST, "", "{\"nome\":\"" + nome.toUpperCase() + "\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Já existe")));
        pedir(admin, HttpMethod.POST, "", "{\"nome\":\"Outra\",\"documento\":\"11.222.333/0001-82\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("CNPJ inválido")));

        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje, hoje.plusYears(1), 5, 120, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instituicao.vigente.vagasAluno").value(120))
                .andExpect(jsonPath("$.instituicao.vigente.segmentos[0].nome").value("Medicina"))
                .andExpect(jsonPath("$.contratos[0].situacao").value("VIGENTE"))
                .andExpect(jsonPath("$.historico[0].posterior").value(containsString("5 vagas de professor · 120 vagas de aluno")));
        long vigente = ((Number) JsonPath.read(pedir(admin, HttpMethod.GET, "/" + id, null).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), "$.contratos[0].id")).longValue();

        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusMonths(6), hoje.plusYears(2), 1, 1, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("O período coincide")));
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusYears(1).plusDays(1), hoje.plusYears(2), 0, 0, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("ao menos uma vaga")));
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusYears(1).plusDays(1), hoje.plusYears(2), 2, 40, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instituicao.proximo.vagasAluno").value(40))
                .andExpect(jsonPath("$.contratos[0].situacao").value("AGENDADO"));

        pedir(admin, HttpMethod.PUT, "/" + id + "/contratos/" + vigente, contrato(hoje.minusDays(1), hoje.plusYears(1), 5, 150, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("primeiro dia")));
        pedir(admin, HttpMethod.PUT, "/" + id + "/contratos/" + vigente, contrato(hoje, hoje.plusYears(1), 5, 150, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instituicao.vigente.vagasAluno").value(150))
                .andExpect(jsonPath("$.historico[0].acao").value("EDITAR_CONTRATO"))
                .andExpect(jsonPath("$.historico[0].anterior").value(containsString("120 vagas de aluno")));

        pedir(admin, HttpMethod.POST, "/" + id + "/contratos/" + vigente + "/encerrar", "{\"motivo\":\" \"}").andExpect(status().isBadRequest());
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos/" + vigente + "/encerrar", "{\"motivo\":\"Rescisão a pedido\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instituicao.vigente").value(nullValue()))
                .andExpect(jsonPath("$.contratos[1].situacao").value("ENCERRADO"))
                .andExpect(jsonPath("$.contratos[1].motivoEncerramento").value("Rescisão a pedido"))
                .andExpect(jsonPath("$.historico[0].acao").value("ENCERRAR"));
        pedir(admin, HttpMethod.PUT, "/" + id + "/contratos/" + vigente, contrato(hoje, hoje.plusYears(1), 5, 150, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("encerrado não muda")));
        // Encerrado, o contrato libera o período: um novo pode começar hoje.
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje, hoje.plusMonths(3), 1, 10, 1)).andExpect(status().isOk());

        pedir(admin, HttpMethod.GET, "", null).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + id + ")].vigente.vagasAluno").value(contains(10)))
                .andExpect(jsonPath("$[?(@.id==" + id + ")].proximo.vagasAluno").value(contains(40)));
    }

    @Test
    void inativarExigeContratosEncerradosESegmentoContratadoNaoSaiDoBanco() throws Exception {
        long id = criar();
        db.update("insert into segmento(nome,descricao,ordem,situacao) values (?, '', 99, 'RASCUNHO')", "Seg " + nome);
        long segmento = db.queryForObject("select id from segmento where nome=?", Long.class, "Seg " + nome);
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusDays(10), hoje.plusDays(40), 1, 1, segmento))
                .andExpect(status().isOk());
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusDays(50), hoje.plusDays(60), 1, 1, 987654321L))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("não existe")));

        String inativa = "{\"nome\":\"" + nome + "\",\"documento\":\"\",\"situacao\":\"INATIVA\"}";
        pedir(admin, HttpMethod.PUT, "/" + id, inativa).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Encerre os contratos")));

        mvc.perform(request(HttpMethod.DELETE, "/segmentos/" + segmento).header("Authorization", "Bearer " + tokens.gerarToken(admin)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("contratos vinculados")));

        long contrato = db.queryForObject("select id from contrato_institucional where instituicao_id=?", Long.class, id);
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos/" + contrato + "/encerrar", "{\"motivo\":\"Desistência\"}").andExpect(status().isOk());
        pedir(admin, HttpMethod.PUT, "/" + id, inativa).andExpect(status().isOk())
                .andExpect(jsonPath("$.instituicao.situacao").value("INATIVA"))
                .andExpect(jsonPath("$.instituicao.documento").value(nullValue()))
                .andExpect(jsonPath("$.historico[0].posterior").value(endsWith("inativa")));
        pedir(admin, HttpMethod.POST, "/" + id + "/contratos", contrato(hoje.plusDays(10), hoje.plusDays(40), 1, 1, 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("Reative")));
    }

    @Test
    void soAAdministracaoCadastra() throws Exception {
        long id = criar();
        for (RoleEnum papel : new RoleEnum[]{RoleEnum.STUDENT, RoleEnum.PROFESSOR}) {
            User outra = conta(papel);
            pedir(outra, HttpMethod.GET, "", null).andExpect(status().isForbidden());
            pedir(outra, HttpMethod.GET, "/" + id, null).andExpect(status().isForbidden());
            pedir(outra, HttpMethod.POST, "", "{\"nome\":\"X\"}").andExpect(status().isForbidden());
        }
        pedir(admin, HttpMethod.GET, "/999999999", null).andExpect(status().isNotFound());
    }
}
