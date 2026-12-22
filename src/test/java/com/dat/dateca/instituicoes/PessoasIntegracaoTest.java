package com.dat.dateca.instituicoes;

import com.dat.dateca.comunicacao.contracts.Email;
import com.dat.dateca.comunicacao.contracts.EntregaEmail;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.infra.security.TokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gestores, convites por e-mail, aceite e saída (M6, I2) e o acesso que a vaga dá (I3). Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class PessoasIntegracaoTest {
    private static final Pattern TOKEN = Pattern.compile("/convite#token=([A-Za-z0-9_-]+)");
    private static final String SENHA = "senha-bem-comprida";

    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;
    @MockitoBean EntregaEmail correio;

    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
    private MockMvc mvc;
    private User admin;
    private String sufixo;
    private long instituicao;

    @BeforeEach
    void preparar() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", RoleEnum.ADMIN));
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        var corpo = pedir(admin, HttpMethod.POST, "/instituicoes", "{\"nome\":\"Hospital " + sufixo + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        instituicao = ((Number) JsonPath.read(corpo, "$.instituicao.id")).longValue();
        long segmento = db.queryForObject("select min(id) from segmento", Long.class);
        pedir(admin, HttpMethod.POST, "/instituicoes/" + instituicao + "/contratos", """
                {"inicio":"%s","fim":"%s","vagasProfessor":1,"vagasAluno":1,"segmentos":[%d]}
                """.formatted(hoje, hoje.plusDays(30), segmento)).andExpect(status().isOk());
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, rota);
        if (conta != null) pedido.header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private String email(String nome) {
        return nome + "." + sufixo + "@exemplo.test";
    }

    private ResultActions convidar(User autor, String base, String email, String papel) throws Exception {
        return pedir(autor, HttpMethod.POST, base + "/convites", "{\"email\":\"" + email + "\",\"papel\":\"" + papel + "\"}");
    }

    /** Token do último e-mail enviado ao destino. */
    private String token(String destino) {
        var enviado = ArgumentCaptor.forClass(Email.class);
        verify(correio, atLeastOnce()).enviar(enviado.capture());
        var email = enviado.getAllValues().stream().filter(e -> e.destino().equals(destino)).reduce((a, b) -> b).orElseThrow();
        var achado = TOKEN.matcher(email.corpo());
        assertTrue(achado.find(), email.corpo());
        return achado.group(1);
    }

    private User aluno(String email) throws Exception {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000_000L, 999_999_999_999L);
        pedir(null, HttpMethod.POST, "/aluno/cadastrar", """
                {"registrationNumber":%d,"name":"Aluna %s","phone":"11999990000","email":"%s","password":"%s"}
                """.formatted(matricula, sufixo, email, SENHA)).andExpect(status().isCreated());
        em.flush();
        return (User) usuarios.findByLogin(Long.toString(matricula));
    }

    private int idDoConvite(User autor, String base) throws Exception {
        var corpo = pedir(autor, HttpMethod.GET, base, null).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(corpo, "$.convites[0].id");
    }

    @Test
    void conviteReservaAVagaEOAlunoAceitaComAContaDoMesmoEmail() throws Exception {
        String base = "/instituicoes/" + instituicao;
        var ana = aluno(email("ana"));
        var outro = aluno(email("outro"));

        convidar(admin, base, " " + email("ANA") + " ", "ALUNO").andExpect(status().isOk())
                .andExpect(jsonPath("$.alunos.total").value(1))
                .andExpect(jsonPath("$.alunos.ocupadas").value(1))
                .andExpect(jsonPath("$.convites[0].email").value(email("ana")))
                .andExpect(jsonPath("$.convites[0].estado").value("PENDENTE"));
        String token = token(email("ana"));
        var enviado = ArgumentCaptor.forClass(Email.class);
        verify(correio).enviar(enviado.capture());
        assertEquals("DATECA • Convite de Hospital " + sufixo, enviado.getValue().assunto());
        assertTrue(enviado.getValue().corpo().contains("http://localhost:4200/convite#token="));

        convidar(admin, base, email("ana"), "ALUNO").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Já há um convite pendente para esse e-mail."));
        convidar(admin, base, email("bia"), "ALUNO").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("Não há vaga de aluno livre: o contrato tem 1,")));
        convidar(admin, base, "sem-arroba", "ALUNO").andExpect(status().isConflict());

        int convite = idDoConvite(admin, base + "/pessoas");
        pedir(outro, HttpMethod.GET, "/convites", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.convites", hasSize(0)));
        pedir(outro, HttpMethod.POST, "/convites/" + convite + "/aceitar", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Convite não encontrado para a sua conta."));

        pedir(ana, HttpMethod.GET, "/convites", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participacao").value(nullValue()))
                .andExpect(jsonPath("$.convites[0].instituicao").value("Hospital " + sufixo))
                .andExpect(jsonPath("$.convites[0].papel").value("ALUNO"));
        pedir(ana, HttpMethod.POST, "/convites/" + convite + "/aceitar", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participacao.nome").value("Hospital " + sufixo))
                .andExpect(jsonPath("$.participacao.papel").value("ALUNO"))
                .andExpect(jsonPath("$.convites", hasSize(0)));
        pedir(null, HttpMethod.POST, "/convites/abrir", "{\"token\":\"" + token + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACEITO"));
        pedir(admin, HttpMethod.GET, base + "/pessoas", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.membros[0].nome").value("Aluna " + sufixo))
                .andExpect(jsonPath("$.membros[0].email").value(email("ana")))
                .andExpect(jsonPath("$.convites", hasSize(0)))
                .andExpect(jsonPath("$.alunos.ocupadas").value(1));
        convidar(admin, base, email("ana"), "ALUNO").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Essa pessoa já participa da instituição."));

        long contrato = db.queryForObject("select id from contrato_institucional where instituicao_id=?", Long.class, instituicao);
        long segmento = db.queryForObject("select min(id) from segmento", Long.class);
        pedir(admin, HttpMethod.PUT, base + "/contratos/" + contrato, """
                {"inicio":"%s","fim":"%s","vagasProfessor":1,"vagasAluno":0,"segmentos":[%d]}
                """.formatted(hoje, hoje.plusDays(30), segmento)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", startsWith("Há 1 aluno entre participantes")));

        pedir(ana, HttpMethod.POST, "/convites/sair", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participacao").value(nullValue()));
        pedir(admin, HttpMethod.GET, base, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.historico[*].acao", hasItems("CONVIDAR", "ACEITAR", "SAIR")));
        pedir(admin, HttpMethod.GET, base + "/pessoas", null)
                .andExpect(jsonPath("$.membros", hasSize(0)))
                .andExpect(jsonPath("$.alunos.ocupadas").value(0));
    }

    @Test
    void gestorCriaOAcessoPeloLinkConvidaProfessorENaoSaiSozinho() throws Exception {
        String gestora = email("gestora");
        convidar(admin, "/instituicoes/" + instituicao, gestora, "GESTOR").andExpect(status().isOk());
        String token = token(gestora);
        pedir(null, HttpMethod.POST, "/convites/abrir", "{\"token\":\"" + token + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.papel").value("GESTOR"))
                .andExpect(jsonPath("$.email").value(gestora))
                .andExpect(jsonPath("$.estado").value("PENDENTE"));
        pedir(null, HttpMethod.POST, "/convites/abrir", "{\"token\":\"outro\"}").andExpect(status().isNotFound());
        pedir(null, HttpMethod.POST, "/convites/cadastro", """
                {"token":"%s","nome":"Gestora","senha":"curta"}""".formatted(token)).andExpect(status().isConflict());
        pedir(null, HttpMethod.POST, "/convites/cadastro", """
                {"token":"%s","nome":"Gestora Geral","senha":"%s"}""".formatted(token, SENHA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACEITO"));
        pedir(null, HttpMethod.POST, "/convites/cadastro", """
                {"token":"%s","nome":"Gestora Geral","senha":"%s"}""".formatted(token, SENHA)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("O convite já foi aceito."));
        var gestor = (User) usuarios.findByLogin(gestora);
        assertEquals(RoleEnum.GESTOR, gestor.getRoles());
        assertTrue(gestor.isEnabled());

        pedir(gestor, HttpMethod.GET, "/gestao", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Hospital " + sufixo))
                .andExpect(jsonPath("$.membros[0].nome").value("Gestora Geral"))
                .andExpect(jsonPath("$.professores.total").value(1));
        pedir(gestor, HttpMethod.GET, "/instituicoes", null).andExpect(status().isForbidden());
        pedir(gestor, HttpMethod.GET, "/questao", null).andExpect(status().isForbidden());
        pedir(admin, HttpMethod.GET, "/gestao", null).andExpect(status().isForbidden());
        var semInstituicao = usuarios.save(new User(null, email("solto"), "hash", RoleEnum.GESTOR));
        pedir(semInstituicao, HttpMethod.GET, "/gestao", null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", startsWith("Sua conta não gerencia")));

        String prof = email("prof");
        convidar(gestor, "/gestao", prof, "PROFESSOR").andExpect(status().isOk())
                .andExpect(jsonPath("$.professores.ocupadas").value(1));
        String doProfessor = token(prof);
        var enviado = ArgumentCaptor.forClass(Email.class);
        verify(correio, times(2)).enviar(enviado.capture());
        assertTrue(enviado.getValue().corpo().contains("http://localhost:4201/convite#token="));
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000_000L, 999_999_999_999L);
        pedir(null, HttpMethod.POST, "/convites/cadastro", """
                {"token":"%s","nome":"Professor Novo","telefone":"11988887777","matricula":%d,"senha":"%s"}
                """.formatted(doProfessor, matricula, SENHA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ACEITO"));
        em.flush();
        var professor = (User) usuarios.findByLogin(Long.toString(matricula));
        assertEquals(RoleEnum.PROFESSOR, professor.getRoles());
        assertTrue(professor.isEnabled());
        assertEquals(prof, db.queryForObject("select email from professors where usuario_id=?", String.class, professor.getId()));
        pedir(professor, HttpMethod.GET, "/convites", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participacao.papel").value("PROFESSOR"));

        var corpo = pedir(gestor, HttpMethod.GET, "/gestao", null).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        java.util.List<Integer> gestores = JsonPath.read(corpo, "$.membros[?(@.papel=='GESTOR')].id");
        int membroGestor = gestores.get(0);
        java.util.List<Integer> professores = JsonPath.read(corpo, "$.membros[?(@.papel=='PROFESSOR')].id");
        pedir(gestor, HttpMethod.POST, "/gestao/membros/" + membroGestor + "/remover", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Para deixar a gestão, use Sair da instituição."));
        pedir(gestor, HttpMethod.POST, "/convites/sair", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Você é o único gestor. Convide outro gestor antes de sair."));
        pedir(gestor, HttpMethod.POST, "/gestao/membros/" + professores.get(0) + "/remover", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.membros", hasSize(1)))
                .andExpect(jsonPath("$.professores.ocupadas").value(0));
        pedir(professor, HttpMethod.GET, "/convites", null).andExpect(jsonPath("$.participacao").value(nullValue()));
    }

    @Test
    void conviteVencidoRecusadoOuCanceladoLiberaAVagaEFalhaDeEnvioNaoGrava() throws Exception {
        String base = "/instituicoes/" + instituicao;
        var ana = aluno(email("ana"));
        convidar(admin, base, email("ana"), "ALUNO").andExpect(status().isOk());
        db.update("update instituicao_convite set expira_em=now(6) - interval 1 minute where instituicao_id=?", instituicao);
        pedir(admin, HttpMethod.GET, base + "/pessoas", null)
                .andExpect(jsonPath("$.alunos.ocupadas").value(0))
                .andExpect(jsonPath("$.convites[0].estado").value("VENCIDO"));
        pedir(ana, HttpMethod.GET, "/convites", null).andExpect(jsonPath("$.convites", hasSize(0)));
        int vencido = idDoConvite(admin, base + "/pessoas");
        pedir(ana, HttpMethod.POST, "/convites/" + vencido + "/aceitar", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("O convite venceu. Peça um novo à gestão da instituição."));

        convidar(admin, base, email("ana"), "ALUNO").andExpect(status().isOk());
        int recusado = idDoConvite(admin, base + "/pessoas");
        pedir(ana, HttpMethod.POST, "/convites/" + recusado + "/recusar", null).andExpect(status().isOk());
        pedir(admin, HttpMethod.GET, base + "/pessoas", null)
                .andExpect(jsonPath("$.alunos.ocupadas").value(0))
                .andExpect(jsonPath("$.convites[0].estado").value("RECUSADO"));

        convidar(admin, base, email("bia"), "ALUNO").andExpect(status().isOk());
        int cancelado = idDoConvite(admin, base + "/pessoas");
        pedir(admin, HttpMethod.POST, base + "/convites/" + cancelado + "/cancelar", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.convites[0].estado").value("CANCELADO"))
                .andExpect(jsonPath("$.alunos.ocupadas").value(0));
        pedir(admin, HttpMethod.POST, base + "/convites/" + cancelado + "/cancelar", null).andExpect(status().isConflict());

        pedir(ana, HttpMethod.GET, "/gestao", null).andExpect(status().isForbidden());

        // A falha marca a transação para desfazer; o teste termina aqui.
        doThrow(new RuntimeException("smtp")).when(correio).enviar(any());
        convidar(admin, base, email("caio"), "ALUNO").andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message", startsWith("Não foi possível enviar o e-mail do convite")));
    }

    @Test
    void vagaAceitaDaOAcessoDoContratoEnquantoEleVigora() throws Exception {
        String base = "/instituicoes/" + instituicao;
        String nome = "Hospital " + sufixo;
        String simulado = "$.recursos[?(@.recurso=='SIMULADO')]";
        db.update("""
                update plano_beneficio set modo='LIMITADO', limite=1 where recurso='SIMULADO'
                and plano_id=(select id from plano where gratuito and publico='ALUNO')""");
        var ana = aluno(email("ana"));
        pedir(ana, HttpMethod.GET, "/acessos/me", null).andExpect(status().isOk())
                .andExpect(jsonPath(simulado + ".modo", contains("LIMITADO")))
                .andExpect(jsonPath("$.instituicao").value(nullValue()));

        convidar(admin, base, email("ana"), "ALUNO").andExpect(status().isOk());
        pedir(ana, HttpMethod.GET, "/acessos/me", null).andExpect(jsonPath(simulado + ".modo", contains("LIMITADO")));
        int convite = idDoConvite(admin, base + "/pessoas");
        pedir(ana, HttpMethod.POST, "/convites/" + convite + "/aceitar", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.participacao.acessoAte").value(hoje.plusDays(30).toString()));

        String fim = hoje.plusDays(31).atStartOfDay(ClockConfig.FUSO).toInstant().toString();
        pedir(ana, HttpMethod.GET, "/acessos/me", null).andExpect(status().isOk())
                .andExpect(jsonPath(simulado + ".modo", contains("LIVRE")))
                .andExpect(jsonPath(simulado + ".origem.tipo", contains("INSTITUICAO")))
                .andExpect(jsonPath(simulado + ".origem.nome", contains(nome)))
                .andExpect(jsonPath("$.recursos[*].modo", everyItem(is("LIVRE"))))
                .andExpect(jsonPath("$.segmentos[0].origens[*].tipo", hasItem("INSTITUICAO")))
                .andExpect(jsonPath("$.instituicao.nome").value(nome))
                .andExpect(jsonPath("$.instituicao.vigente").value(true))
                .andExpect(jsonPath("$.instituicao.fim").value(fim));
        pedir(admin, HttpMethod.GET, "/acessos/contas/" + ana.getId(), null).andExpect(status().isOk())
                .andExpect(jsonPath(simulado + ".origem.instituicao", contains((int) instituicao)))
                .andExpect(jsonPath("$.instituicao.id").value((int) instituicao));

        long contrato = db.queryForObject("select id from contrato_institucional where instituicao_id=?", Long.class, instituicao);
        pedir(admin, HttpMethod.POST, base + "/contratos/" + contrato + "/encerrar", "{\"motivo\":\"Fim do semestre\"}")
                .andExpect(status().isOk());
        pedir(ana, HttpMethod.GET, "/acessos/me", null).andExpect(status().isOk())
                .andExpect(jsonPath(simulado + ".modo", contains("LIMITADO")))
                .andExpect(jsonPath(simulado + ".origem.tipo", contains("GRATUITO")))
                .andExpect(jsonPath("$.segmentos[0].origens[*].tipo", not(hasItem("INSTITUICAO"))))
                .andExpect(jsonPath("$.instituicao.vigente").value(false))
                .andExpect(jsonPath("$.instituicao.fim").value(nullValue()));
        pedir(ana, HttpMethod.GET, "/convites", null)
                .andExpect(jsonPath("$.participacao.nome").value(nome))
                .andExpect(jsonPath("$.participacao.acessoAte").value(nullValue()));

        pedir(ana, HttpMethod.POST, "/convites/sair", null).andExpect(status().isOk());
        pedir(ana, HttpMethod.GET, "/acessos/me", null).andExpect(jsonPath("$.instituicao").value(nullValue()));
    }
}
