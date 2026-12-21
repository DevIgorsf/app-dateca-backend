package com.dat.dateca.questoes;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class SegmentosIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate db;

    private final String nome = "Segmento " + UUID.randomUUID();
    private MockMvc mvc;
    private User admin;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, "/segmentos" + rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private static String corpo(String nome, String situacao, long revisao) {
        return "{\"nome\":\"%s\",\"descricao\":\" Provas \",\"ordem\":5,\"situacao\":\"%s\",\"revisao\":%d}"
                .formatted(nome, situacao, revisao);
    }

    private static String novo(String nome) {
        return "{\"nome\":\"%s\",\"descricao\":\" Provas \",\"ordem\":5}".formatted(nome);
    }

    private int criar(String nome) throws Exception {
        String resposta = pedir(admin, HttpMethod.POST, "", novo(nome)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("RASCUNHO")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(resposta, "$.id");
    }

    @Test
    void medicinaRecebeOConteudoExistenteEONovo() throws Exception {
        assertThat(db.queryForObject("select nome from segmento where id=1", String.class)).isEqualTo("Medicina");
        long antes = questoesDeMedicina();
        String prova = UUID.randomUUID().toString();
        db.update("""
                insert into prova(id,criador_id,criada_em,publicada,gabarito_ao_final,versao,usuario_importador_id,oficial)
                values (uuid_to_bin(?),uuid_to_bin(uuid()),now(6),true,false,1,?,true)
                """, prova, admin.getId());
        for (int i = 0; i < 2; i++)
            db.update("insert into prova_questao(id,ordem,prova_id,anulada) values (uuid_to_bin(uuid()),?,uuid_to_bin(?),false)", i, prova);
        assertThat(questoesDeMedicina()).isEqualTo(antes + 2);
        pedir(admin, HttpMethod.DELETE, "/1", null).andExpect(status().isConflict());
        assertThat(db.queryForObject("select count(*) from segmento where id=1", Integer.class)).isOne();
    }

    private long questoesDeMedicina() throws Exception {
        String lista = pedir(admin, HttpMethod.GET, "", null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> total = JsonPath.read(lista, "$[?(@.id==1)].questoes");
        return total.getFirst().longValue();
    }

    @Test
    void criaAtivaEDesativaComHistorico() throws Exception {
        int id = criar("  " + nome + " ");
        pedir(admin, HttpMethod.GET, "", null).andExpect(jsonPath("$[*].nome").value(hasItem(nome)));
        pedir(admin, HttpMethod.PUT, "/" + id, corpo(nome, "ATIVO", 0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.revisao").value(1)).andExpect(jsonPath("$.descricao").value("Provas"));
        // Edição feita sobre uma versão antiga, como em duas abas.
        pedir(admin, HttpMethod.PUT, "/" + id, corpo("Outro " + nome, "INATIVO", 0)).andExpect(status().isConflict());
        pedir(admin, HttpMethod.PUT, "/" + id, corpo(nome, "RASCUNHO", 1)).andExpect(status().isConflict());
        pedir(admin, HttpMethod.PUT, "/" + id, corpo(nome, "INATIVO", 1)).andExpect(status().isOk());

        pedir(admin, HttpMethod.DELETE, "/" + id, null).andExpect(status().isNoContent());
        pedir(admin, HttpMethod.DELETE, "/" + id, null).andExpect(status().isNotFound());
        pedir(admin, HttpMethod.GET, "/" + id + "/historico", null).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].acao").value("EXCLUIR")).andExpect(jsonPath("$[3].acao").value("CRIAR"))
                .andExpect(jsonPath("$[0].autor").value(admin.getId()))
                .andExpect(r -> assertThat(Instant.parse(JsonPath.read(r.getResponse().getContentAsString(), "$[0].data")))
                        .isCloseTo(Instant.now(), within(5, ChronoUnit.MINUTES)));
    }

    @Test
    void recusaNomeRepetidoEDadosInvalidos() throws Exception {
        int id = criar(nome);
        pedir(admin, HttpMethod.POST, "", novo("MEDICÍNA")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Já existe um segmento com esse nome."));
        pedir(admin, HttpMethod.PUT, "/" + id, corpo("medicina", "ATIVO", 0)).andExpect(status().isConflict());
        pedir(admin, HttpMethod.POST, "", novo("   ")).andExpect(status().isBadRequest());
        pedir(admin, HttpMethod.POST, "", novo("x".repeat(101))).andExpect(status().isBadRequest());
        pedir(admin, HttpMethod.PUT, "/999999999", corpo(nome + "2", "ATIVO", 0)).andExpect(status().isNotFound());
    }

    @Test
    void somenteAdministradorAcessa() throws Exception {
        for (var papel : List.of(RoleEnum.PROFESSOR, RoleEnum.STUDENT)) {
            var outro = conta(papel);
            pedir(outro, HttpMethod.GET, "", null).andExpect(status().isForbidden());
            pedir(outro, HttpMethod.GET, "/1/historico", null).andExpect(status().isForbidden());
            pedir(outro, HttpMethod.POST, "", novo(nome)).andExpect(status().isForbidden());
            pedir(outro, HttpMethod.PUT, "/1", corpo(nome, "INATIVO", 0)).andExpect(status().isForbidden());
            pedir(outro, HttpMethod.DELETE, "/1", null).andExpect(status().isForbidden());
        }
    }
}
