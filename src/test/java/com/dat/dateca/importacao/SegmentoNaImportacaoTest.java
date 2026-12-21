package com.dat.dateca.importacao;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class SegmentoNaImportacaoTest {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager em;

    private MockMvc mvc;
    private User admin;
    private int direito;

    @BeforeEach
    void preparar() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        direito = novoSegmento("Direito");
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private int novoSegmento(String nome) throws Exception {
        return JsonPath.read(pedir(admin, 201, HttpMethod.POST, "/segmentos",
                "{\"nome\":\"%s %s\",\"ordem\":9}".formatted(nome, UUID.randomUUID())), "$.id");
    }

    private String pedir(User conta, int esperado, HttpMethod metodo, String rota, String corpo) throws Exception {
        em.flush();
        em.clear();
        var pedido = request(metodo, rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        var resposta = mvc.perform(pedido).andReturn().getResponse();
        String texto = resposta.getContentAsString(StandardCharsets.UTF_8);
        assertThat(resposta.getStatus()).as(texto).isEqualTo(esperado);
        return texto;
    }

    private String rascunho(User autor) throws Exception {
        return "/importacao/provas/" + JsonPath.read(
                pedir(autor, 200, HttpMethod.POST, "/importacao/provas/rascunhos?title=Prova", null), "$.importJobId");
    }

    private static String prova(Integer segmento) {
        return """
                {"title":"Prova","questions":[{"number":1,"statement":"Enunciado","annulled":false,"needsReview":false,
                 "correctAlternativeLabel":"A","alternatives":[{"label":"A","text":"Sim"},{"label":"B","text":"Não"}]}]
                 %s}""".formatted(segmento == null ? "" : ",\"segmentoId\":" + segmento);
    }

    private String publicar(User autor, String rota) throws Exception {
        return JsonPath.read(pedir(autor, 200, HttpMethod.POST, rota + "/publicar", "{\"paraAlunos\":true}"), "$.provaId");
    }

    private Integer segmento(String provaId) throws Exception {
        return JsonPath.read(pedir(admin, 200, HttpMethod.GET, "/prova/admin/" + provaId, null), "$.segmentoId");
    }

    private int questoes(int segmento) throws Exception {
        List<Integer> total = JsonPath.read(pedir(admin, 200, HttpMethod.GET, "/segmentos", null), "$[?(@.id==" + segmento + ")].questoes");
        return total.getFirst();
    }

    private void situacao(int segmento, String situacao) {
        db.update("update segmento set situacao=? where id=?", situacao, segmento);
    }

    @Test
    void aProvaENovasVersoesFicamNoSegmentoEscolhido() throws Exception {
        String rota = rascunho(admin);
        assertThat(JsonPath.<Integer>read(pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(direito)), "$.segmentoId")).isEqualTo(direito);
        // Um cliente anterior não envia o campo e não pode apagar a escolha.
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(null));
        String primeira = publicar(admin, rota);
        assertThat(segmento(primeira)).isEqualTo(direito);
        assertThat(questoes(direito)).isEqualTo(1);

        String segunda = JsonPath.read(pedir(admin, 200, HttpMethod.PUT, "/prova/admin/" + primeira + "/edicao?aplicar=true", prova(1)), "$.provaId");
        assertThat(segmento(segunda)).isEqualTo(direito);
        assertThat(questoes(direito)).isEqualTo(1);
    }

    @Test
    void corrigeTodasAsVersoesComHistoricoNosDoisSegmentos() throws Exception {
        String rota = rascunho(admin);
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(null));
        String primeira = publicar(admin, rota);
        assertThat(segmento(primeira)).isEqualTo(1);
        String segunda = JsonPath.read(pedir(admin, 200, HttpMethod.PUT, "/prova/admin/" + primeira + "/edicao?aplicar=true", prova(null)), "$.provaId");
        int medicina = questoes(1);

        String destino = "{\"segmentoId\":" + direito + "}";
        pedir(admin, 409, HttpMethod.PUT, "/prova/admin/" + primeira + "/segmento", destino);
        for (int i = 0; i < 2; i++) pedir(admin, 204, HttpMethod.PUT, "/prova/admin/" + segunda + "/segmento", destino);

        assertThat(List.of(segmento(primeira), segmento(segunda))).containsOnly(direito);
        assertThat(questoes(1)).isEqualTo(medicina - 1);
        assertThat(questoes(direito)).isEqualTo(1);
        // Repetir o pedido não duplica o registro.
        List<String> entrou = JsonPath.read(pedir(admin, 200, HttpMethod.GET, "/segmentos/" + direito + "/historico", null), "$[*].acao");
        assertThat(entrou).containsExactly("PROVA_ENTROU", "CRIAR");
        assertThat(JsonPath.<String>read(pedir(admin, 200, HttpMethod.GET, "/segmentos/1/historico", null), "$[0].posterior"))
                .startsWith("\"Prova\" (1 questão) foi para Direito");
        pedir(admin, 409, HttpMethod.DELETE, "/segmentos/" + direito, null);
    }

    @Test
    void recusaSegmentoInexistenteOuInativo() throws Exception {
        String rota = rascunho(admin);
        pedir(admin, 409, HttpMethod.PUT, rota + "/rascunho", prova(999999999));
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(direito));
        situacao(direito, "INATIVO");
        // Desativar o segmento não impede salvar o rascunho, só a publicação.
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(direito));
        pedir(admin, 409, HttpMethod.POST, rota + "/publicar", "{\"paraAlunos\":true}");
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(1));
        String publicada = publicar(admin, rota);
        pedir(admin, 409, HttpMethod.PUT, "/prova/admin/" + publicada + "/segmento", "{\"segmentoId\":" + direito + "}");
        assertThat(segmento(publicada)).isEqualTo(1);
    }

    @Test
    void excluirOSegmentoVazioDevolveORascunhoSemEscolha() throws Exception {
        String rota = rascunho(admin);
        pedir(admin, 200, HttpMethod.PUT, rota + "/rascunho", prova(direito));
        pedir(admin, 204, HttpMethod.DELETE, "/segmentos/" + direito, null);
        assertThat(JsonPath.<Integer>read(pedir(admin, 200, HttpMethod.GET, rota + "/rascunho", null), "$.segmentoId")).isNull();
        pedir(admin, 409, HttpMethod.DELETE, "/segmentos/1", null);
    }

    @Test
    void professorNaoEscolheNemCorrigeOSegmento() throws Exception {
        var professor = conta(RoleEnum.PROFESSOR);
        String rota = rascunho(professor);
        pedir(professor, 200, HttpMethod.PUT, rota + "/rascunho", prova(direito));
        String publicada = publicar(professor, rota);
        assertThat(segmento(publicada)).isEqualTo(1);
        pedir(professor, 403, HttpMethod.PUT, "/prova/admin/" + publicada + "/segmento", "{\"segmentoId\":" + direito + "}");
    }
}
