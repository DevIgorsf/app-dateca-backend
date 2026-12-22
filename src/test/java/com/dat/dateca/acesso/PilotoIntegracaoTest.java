package com.dat.dateca.acesso;

import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Piloto da M5: participantes, uso, erros relatados e pesquisa de disposição a pagar. Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class PilotoIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired StudentRepository alunos;
    @Autowired JdbcTemplate db;

    private MockMvc mvc;
    private User admin;
    private User aluna;
    private int piloto;

    @BeforeEach
    void preparar() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        aluna = aluno();
        String criado = ler(pedir(admin, HttpMethod.POST, "/acessos/planos", """
                {"publico":"ALUNO","nome":"Piloto %s","descricao":"Residência"}
                """.formatted(UUID.randomUUID().toString().substring(0, 8))).andExpect(status().isCreated()));
        piloto = JsonPath.read(criado, "$.id");
        marcarPiloto(piloto, true).andExpect(status().isOk()).andExpect(jsonPath("$.piloto").value(true));
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private User aluno() {
        User conta = conta(RoleEnum.STUDENT);
        long matricula = 970001000L + System.nanoTime() % 100000;
        Student perfil = alunos.saveAndFlush(new Student(new StudentCadastro(matricula, "Aluna " + matricula, "1", matricula + "@example.org")));
        db.update("update student set usuario_id=? where id=uuid_to_bin(?)", conta.getId(), perfil.getId().toString());
        return conta;
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private String ler(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private ResultActions marcarPiloto(long plano, boolean marcado) throws Exception {
        String lista = ler(pedir(admin, HttpMethod.GET, "/acessos/planos", null));
        Map<String, Object> atual = JsonPath.<List<Map<String, Object>>>read(lista, "$[?(@.id==" + plano + ")]").getFirst();
        List<Map<String, Object>> beneficios = JsonPath.read(lista, "$[?(@.id==" + plano + ")].beneficios[*]");
        String corpo = beneficios.stream().map(b -> "{\"recurso\":\"%s\",\"modo\":\"LIVRE\"}".formatted(b.get("recurso")))
                .reduce((a, b) -> a + "," + b).orElseThrow();
        return pedir(admin, HttpMethod.PUT, "/acessos/planos/" + plano, """
                {"nome":"%s","descricao":"","ativo":true,"piloto":%s,"revisao":%s,"beneficios":[%s],"segmentos":[1]}
                """.formatted(atual.get("nome"), marcado, atual.get("revisao"), corpo));
    }

    private void liberar(User conta, int diasAtras) throws Exception {
        pedir(admin, HttpMethod.POST, "/acessos/contas/" + conta.getId() + "/liberacoes", """
                {"plano":%d,"ate":"%s","motivo":"Piloto"}
                """.formatted(piloto, LocalDate.now(ClockConfig.FUSO).plusDays(30))).andExpect(status().isOk());
        db.update("update concessao_acesso set inicio = inicio - interval ? day where usuario_id=?", diasAtras, conta.getId());
    }

    @Test
    void painelMedeUsoRelatosEDisposicaoAPagar() throws Exception {
        liberar(aluna, 8);
        db.update("insert into questao_revisao(questao,usuario_id,motivo,descricao) values (?,?,'GABARITO','Gabarito errado')",
                UUID.randomUUID().toString(), aluna.getId());

        String pesquisa = ler(pedir(aluna, HttpMethod.GET, "/piloto/pesquisa", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.pendente").value(true))
                .andExpect(jsonPath("$.faixas[*].rotulo").value(hasItem("De R$ 20 a R$ 39"))));
        int faixa = JsonPath.read(pesquisa, "$.faixas[2].id");
        pedir(aluna, HttpMethod.POST, "/piloto/pesquisa", "{\"faixa\":%d,\"comentario\":\" Vale pelo banco \"}".formatted(faixa))
                .andExpect(status().isNoContent());
        pedir(aluna, HttpMethod.POST, "/piloto/pesquisa", "{\"faixa\":null}").andExpect(status().isConflict());
        pedir(aluna, HttpMethod.GET, "/piloto/pesquisa", null).andExpect(jsonPath("$.pendente").value(false));

        String conta = "$.contas[?(@.conta==" + aluna.getId() + ")]";
        pedir(admin, HttpMethod.GET, "/piloto/painel", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participantes").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath(conta + ".relatos").value(contains(1)))
                .andExpect(jsonPath(conta + ".questoes").value(contains(0)))
                .andExpect(jsonPath(conta + ".resposta").value(contains("De R$ 20 a R$ 39")))
                .andExpect(jsonPath("$.distribuicao[?(@.faixa==" + faixa + ")].respostas").value(contains(1)))
                .andExpect(jsonPath("$.comentarios[*].texto").value(hasItem("Vale pelo banco")))
                .andExpect(jsonPath("$.faixasEditaveis").value(false));
        pedir(admin, HttpMethod.PUT, "/piloto/faixas", "{\"rotulos\":[\"Não\",\"Sim\"]}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("já tem respostas")));
    }

    @Test
    void pesquisaSoApareceParaParticipanteDepoisDeUmaSemana() throws Exception {
        liberar(aluna, 2);
        pedir(aluna, HttpMethod.GET, "/piloto/pesquisa", null).andExpect(jsonPath("$.pendente").value(false))
                .andExpect(jsonPath("$.faixas").isEmpty());
        pedir(aluna, HttpMethod.POST, "/piloto/pesquisa", "{\"faixa\":null}").andExpect(status().isConflict());

        User fora = aluno();
        pedir(fora, HttpMethod.GET, "/piloto/pesquisa", null).andExpect(jsonPath("$.pendente").value(false));

        User recusa = aluno();
        liberar(recusa, 7);
        pedir(recusa, HttpMethod.POST, "/piloto/pesquisa", "{\"faixa\":null}").andExpect(status().isNoContent());
        pedir(admin, HttpMethod.GET, "/piloto/painel", null)
                .andExpect(jsonPath("$.contas[?(@.conta==" + recusa.getId() + ")].resposta").value(contains("Preferiu não responder")));

        // Sem a marcação, o plano deixa de ser do piloto e a conta sai do painel.
        marcarPiloto(piloto, false).andExpect(status().isOk());
        pedir(admin, HttpMethod.GET, "/piloto/painel", null)
                .andExpect(jsonPath("$.contas[?(@.conta==" + aluna.getId() + ")]").isEmpty());
    }

    @Test
    void faixasMudamAntesDasRespostasEAsRotasTemDono() throws Exception {
        if (db.queryForObject("select count(*) from pesquisa_resposta", Integer.class) == 0)
            pedir(admin, HttpMethod.PUT, "/piloto/faixas", "{\"rotulos\":[\" Não pagaria \",\"Até R$ 29\",\"R$ 30 ou mais\"]}")
                    .andExpect(status().isOk()).andExpect(jsonPath("$[*].rotulo").value(contains("Não pagaria", "Até R$ 29", "R$ 30 ou mais")));
        pedir(admin, HttpMethod.PUT, "/piloto/faixas", "{\"rotulos\":[\"Só uma\"]}").andExpect(status().isConflict());
        pedir(admin, HttpMethod.PUT, "/piloto/faixas", "{\"rotulos\":[\"A\",\"a\"]}").andExpect(status().isConflict());

        User professor = conta(RoleEnum.PROFESSOR);
        pedir(professor, HttpMethod.GET, "/piloto/pesquisa", null).andExpect(status().isForbidden());
        pedir(aluna, HttpMethod.GET, "/piloto/painel", null).andExpect(status().isForbidden());
        pedir(aluna, HttpMethod.PUT, "/piloto/faixas", "{\"rotulos\":[\"A\",\"B\"]}").andExpect(status().isForbidden());

        // O gratuito e os planos de professor não podem ser do piloto.
        marcarPiloto(1, true).andExpect(status().isConflict());
        marcarPiloto(4, true).andExpect(status().isConflict());
    }
}
