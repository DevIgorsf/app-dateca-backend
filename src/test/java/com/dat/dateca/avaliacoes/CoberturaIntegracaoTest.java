package com.dat.dateca.avaliacoes;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.infra.security.TokenService;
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

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cobertura do banco oficial e conferência de gabarito (M5). Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class CoberturaIntegracaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate db;

    private MockMvc mvc;
    private User admin;
    private long segmento;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", RoleEnum.ADMIN));
        db.update("insert into segmento(nome,descricao,ordem,situacao) values (?, '', 99, 'RASCUNHO')", "Cobertura " + UUID.randomUUID());
        segmento = db.queryForObject("select max(id) from segmento", Long.class);
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    /** Prova oficial do segmento, com banca e ano, e as questões dela. */
    private String prova(String disciplina, String banca, Integer ano, int questoes) {
        String prova = UUID.randomUUID().toString(), exame = UUID.randomUUID().toString();
        db.update("insert into exams(id,title,institution,year,created_by_user_id,published_at) values (uuid_to_bin(?),'E',?,?,?,now(6))",
                exame, banca, ano, admin.getId());
        db.update("""
                insert into prova(id,criador_id,criada_em,publicada,gabarito_ao_final,versao,usuario_importador_id,oficial,
                                  visibilidade,segmento_id,disciplina)
                values (uuid_to_bin(?),uuid_to_bin(uuid()),now(6),true,false,1,?,true,'TODOS',?,?)
                """, prova, admin.getId(), segmento, disciplina);
        for (int i = 0; i < questoes; i++) {
            String origem = UUID.randomUUID().toString();
            db.update("insert into exam_questions(id,exam_id,statement,ordem) values (uuid_to_bin(?),uuid_to_bin(?),'Q',?)", origem, exame, i);
            db.update("""
                    insert into prova_questao(id,ordem,prova_id,anulada,statement,correct_answer,origem_id)
                    values (uuid_to_bin(uuid()),?,uuid_to_bin(?),false,'Enunciado','A',uuid_to_bin(?))
                    """, i, prova, origem);
        }
        return prova;
    }

    @Test
    void comparaComAMetaPorAreaBancaEAno() throws Exception {
        String pediatria = prova("Pediatria", "SUS-SP", 2025, 3);
        prova("pediatria", "SUS-SP", 2024, 1);
        prova("Dermatologia", null, null, 1);
        // Uma questão revisada no banco editorial: área, especialidade e resolução.
        String revisada = db.queryForObject("select bin_to_uuid(id) from prova_questao where prova_id=uuid_to_bin(?) and ordem=0",
                String.class, pediatria);
        db.update("insert into banco_editorial(questao,disciplina,especialidade,resolucao) values (?,'Pediatria','Neonatologia','Porque sim')", revisada);

        String rota = "/cobertura?segmento=" + segmento;
        String area = "$.areas[?(@.area=='Pediatria')]";
        pedir(admin, HttpMethod.GET, rota, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.total").value(5))
                .andExpect(jsonPath(area + ".meta").value(contains(200)))
                .andExpect(jsonPath(area + ".questoes.total").value(contains(4)))
                .andExpect(jsonPath(area + ".questoes.classificadas").value(contains(1)))
                .andExpect(jsonPath(area + ".questoes.comentadas").value(contains(1)))
                .andExpect(jsonPath(area + ".questoes.conferidas").value(contains(0)))
                .andExpect(jsonPath(area + ".faltam").value(contains(196)))
                .andExpect(jsonPath("$.areas[?(@.area=='Dermatologia')].meta").value(contains((Object) null)))
                .andExpect(jsonPath("$.bancas[0].banca").value("SUS-SP"))
                .andExpect(jsonPath("$.bancas[0].anos[*].ano").value(contains(2025, 2024)))
                .andExpect(jsonPath("$.bancas[?(@.banca==null)].total").value(contains(1)));

        pedir(admin, HttpMethod.PUT, "/prova/admin/" + pediatria + "/gabarito-conferido", "{\"conferido\":true}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.conferido").value(true))
                .andExpect(jsonPath("$.autor").value(admin.getId()));
        pedir(admin, HttpMethod.GET, rota, null).andExpect(jsonPath("$.total.conferidas").value(3));
        pedir(admin, HttpMethod.PUT, "/prova/admin/" + pediatria + "/gabarito-conferido", "{\"conferido\":false}")
                .andExpect(jsonPath("$.conferido").value(false));

        pedir(admin, HttpMethod.PUT, "/cobertura/metas", "[{\"area\":\" Pediatria \",\"minimo\":4},{\"area\":\"Dermatologia\",\"minimo\":10}]")
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].area").value("Pediatria"));
        pedir(admin, HttpMethod.GET, rota, null).andExpect(jsonPath(area + ".faltam").value(contains(0)))
                .andExpect(jsonPath("$.areas[*].area").value(contains("Pediatria", "Dermatologia")));
        pedir(admin, HttpMethod.PUT, "/cobertura/metas", "[{\"area\":\"Cirurgia\",\"minimo\":1},{\"area\":\"cirurgia\",\"minimo\":2}]")
                .andExpect(status().isConflict());
        pedir(admin, HttpMethod.PUT, "/cobertura/metas", "[{\"area\":\"Cirurgia\",\"minimo\":-1}]").andExpect(status().isConflict());
    }

    @Test
    void conferenciaSoNaVersaoAtualDeProvaOficial() throws Exception {
        String antiga = prova("Cirurgia", "X", 2020, 1);
        String atual = prova("Cirurgia", "X", 2021, 1);
        db.update("update prova set proxima_versao_id=uuid_to_bin(?) where id=uuid_to_bin(?)", atual, antiga);
        pedir(admin, HttpMethod.PUT, "/prova/admin/" + antiga + "/gabarito-conferido", "{\"conferido\":true}").andExpect(status().isConflict());
        pedir(admin, HttpMethod.PUT, "/prova/admin/" + UUID.randomUUID() + "/gabarito-conferido", "{\"conferido\":true}").andExpect(status().isNotFound());
        pedir(admin, HttpMethod.GET, "/prova/admin/" + atual + "/gabarito-conferido", null).andExpect(jsonPath("$.conferido").value(false));

        User aluno = usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", RoleEnum.STUDENT));
        pedir(aluno, HttpMethod.GET, "/cobertura", null).andExpect(status().isForbidden());
        pedir(aluno, HttpMethod.PUT, "/prova/admin/" + atual + "/gabarito-conferido", "{\"conferido\":true}").andExpect(status().isForbidden());
    }
}
