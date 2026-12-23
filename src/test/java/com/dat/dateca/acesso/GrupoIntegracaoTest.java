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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plano em grupo: o titular libera o acesso a até quatro colegas pelo código. Cada teste é desfeito no fim. */
@SpringBootTest(properties = "DATECA_METRICS_TOKEN=teste-coleta")
@Transactional
class GrupoIntegracaoTest {
    private static final String SIMULADOS = "$.recursos[?(@.recurso=='SIMULADO')]";

    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired UserRepository usuarios;
    @Autowired StudentRepository alunos;
    @Autowired JdbcTemplate db;

    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
    private MockMvc mvc;
    private User admin;
    private final List<User> turma = new ArrayList<>();
    private final List<Student> perfis = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        admin = conta(RoleEnum.ADMIN);
        for (int i = 0; i < 6; i++) {
            User aluno = conta(RoleEnum.STUDENT);
            long matricula = 970001000L + System.nanoTime() % 100000 + i * 100000L;
            var perfil = alunos.saveAndFlush(new Student(new StudentCadastro(matricula, "Aluna" + i + " Grupo", "1", matricula + "@example.org")));
            db.update("update student set usuario_id=? where id=uuid_to_bin(?)", aluno.getId(), perfil.getId().toString());
            turma.add(aluno);
            perfis.add(perfil);
        }
    }

    private User conta(RoleEnum papel) {
        return usuarios.save(new User(null, UUID.randomUUID().toString(), "hash", papel));
    }

    private ResultActions pedir(User conta, HttpMethod metodo, String rota, String corpo) throws Exception {
        var pedido = request(metodo, "/acessos" + rota).header("Authorization", "Bearer " + tokens.gerarToken(conta));
        if (corpo != null) pedido.contentType(MediaType.APPLICATION_JSON).content(corpo);
        return mvc.perform(pedido);
    }

    private String ler(ResultActions resultado) throws Exception {
        return resultado.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** Edita o plano com SIMULADO no modo pedido e os outros recursos sem limite. */
    private void editar(long plano, String simulado, Boolean grupo) throws Exception {
        String lista = ler(pedir(admin, HttpMethod.GET, "/planos", null).andExpect(status().isOk()));
        Map<String, Object> atual = JsonPath.<List<Map<String, Object>>>read(lista, "$[?(@.id==" + plano + ")]").getFirst();
        List<Map<String, Object>> beneficios = JsonPath.read(lista, "$[?(@.id==" + plano + ")].beneficios[*]");
        String corpo = beneficios.stream().map(b -> "{\"recurso\":\"%s\",\"modo\":\"%s\",\"limite\":null}".formatted(
                b.get("recurso"), "SIMULADO".equals(b.get("recurso")) ? simulado : "LIVRE")).reduce((a, b) -> a + "," + b).orElseThrow();
        pedir(admin, HttpMethod.PUT, "/planos/" + plano, """
                {"nome":"%s","descricao":"Teste","ativo":true,"grupo":%s,"revisao":%s,"beneficios":[%s],"segmentos":[1]}
                """.formatted(atual.get("nome"), grupo, atual.get("revisao"), corpo)).andExpect(status().isOk());
    }

    private int planoEmGrupo() throws Exception {
        String criado = ler(pedir(admin, HttpMethod.POST, "/planos", """
                {"publico":"ALUNO","nome":"Grupo %s","descricao":"Até cinco colegas"}
                """.formatted(UUID.randomUUID().toString().substring(0, 8))).andExpect(status().isCreated()));
        int plano = JsonPath.read(criado, "$.id");
        editar(1, "BLOQUEADO", null);
        editar(plano, "LIVRE", true);
        return plano;
    }

    private int liberar(User aluno, int plano) throws Exception {
        String ficha = ler(pedir(admin, HttpMethod.POST, "/contas/" + aluno.getId() + "/liberacoes",
                "{\"plano\":%d,\"ate\":\"%s\",\"motivo\":\"Grupo de estudos\"}".formatted(plano, hoje.plusDays(30)))
                .andExpect(status().isOk()));
        return JsonPath.read(ficha, "$.concessoes[0].id");
    }

    private ResultActions entrar(User aluno, String codigo) throws Exception {
        return pedir(aluno, HttpMethod.POST, "/me/grupo/entrar", "{\"codigo\":\"" + codigo + "\"}");
    }

    private int avisos(int aluno, String tipo) {
        return db.queryForObject("select count(*) from notificacao where destinatario_id=uuid_to_bin(?) and tipo=?",
                Integer.class, perfis.get(aluno).getId().toString(), tipo);
    }

    @Test
    void titularCompartilhaComAteQuatroColegasPeloCodigo() throws Exception {
        int plano = planoEmGrupo();
        User titular = turma.getFirst();
        pedir(titular, HttpMethod.GET, "/me/grupo", null).andExpect(status().isNoContent());
        pedir(admin, HttpMethod.GET, "/planos", null).andExpect(jsonPath("$[?(@.id==" + plano + ")].grupo").value(contains(true)));
        int liberacao = liberar(titular, plano);

        String meu = ler(pedir(titular, HttpMethod.GET, "/me/grupo", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.posicao").value("TITULAR"))
                .andExpect(jsonPath("$.vigente").value(true))
                .andExpect(jsonPath("$.pessoas").value(1))
                .andExpect(jsonPath("$.maximo").value(5))
                .andExpect(jsonPath("$.planos[0]").value(startsWith("Grupo ")))
                .andExpect(jsonPath("$.integrantes[0].titular").value(true)));
        String codigo = JsonPath.read(meu, "$.codigo");
        assertThat(codigo).hasSize(8);
        pedir(titular, HttpMethod.GET, "/me/grupo", null).andExpect(jsonPath("$.codigo").value(codigo));

        pedir(turma.get(1), HttpMethod.GET, "/me/grupo/convites/" + codigo.toLowerCase(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.titular").value("Aluna0"))
                .andExpect(jsonPath("$.vigente").value(true))
                .andExpect(jsonPath("$.pessoas").value(1));
        pedir(turma.get(1), HttpMethod.GET, "/me/grupo/convites/AAAAAAAA", null).andExpect(status().isNotFound());
        pedir(turma.get(1), HttpMethod.GET, "/me", null).andExpect(jsonPath(SIMULADOS + ".modo").value(contains("BLOQUEADO")));

        entrar(turma.get(1), codigo.substring(0, 4).toLowerCase() + "-" + codigo.substring(4)).andExpect(status().isOk())
                .andExpect(jsonPath("$.posicao").value("MEMBRO"))
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andExpect(jsonPath("$.pessoas").value(2));
        pedir(turma.get(1), HttpMethod.GET, "/me", null)
                .andExpect(jsonPath(SIMULADOS + ".modo").value(contains("LIVRE")))
                .andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("GRUPO")));
        entrar(turma.get(1), codigo).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("já faz parte")));
        entrar(titular, codigo).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("próprio grupo")));
        for (int i = 2; i <= 4; i++) entrar(turma.get(i), codigo).andExpect(status().isOk());
        entrar(turma.get(5), codigo).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("5 pessoas")));
        assertThat(avisos(0, "GRUPO_MEMBROS")).isEqualTo(4);

        pedir(admin, HttpMethod.POST, "/contas/" + turma.get(2).getId() + "/liberacoes",
                "{\"plano\":%d,\"ate\":\"%s\",\"motivo\":\"Outro\"}".formatted(plano, hoje.plusDays(5)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("sair do grupo")));

        pedir(titular, HttpMethod.DELETE, "/me/grupo/membros/" + turma.get(1).getId(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.pessoas").value(4));
        assertThat(avisos(1, "GRUPO_REMOVIDO")).isOne();
        pedir(turma.get(1), HttpMethod.GET, "/me", null).andExpect(jsonPath(SIMULADOS + ".modo").value(contains("BLOQUEADO")));
        pedir(turma.get(1), HttpMethod.GET, "/me/grupo", null).andExpect(status().isNoContent());
        entrar(turma.get(5), codigo).andExpect(status().isOk());

        pedir(turma.get(3), HttpMethod.POST, "/me/grupo/sair", null).andExpect(status().isNoContent());
        pedir(turma.get(3), HttpMethod.POST, "/me/grupo/sair", null).andExpect(status().isConflict());

        String novo = JsonPath.read(ler(pedir(titular, HttpMethod.POST, "/me/grupo/codigo", null).andExpect(status().isOk())), "$.codigo");
        assertThat(novo).isNotEqualTo(codigo);
        entrar(turma.get(3), codigo).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("Nenhum grupo")));

        pedir(admin, HttpMethod.GET, "/contas/" + titular.getId() + "/grupo", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andExpect(jsonPath("$.integrantes.length()").value(4))
                .andExpect(jsonPath("$.integrantes[1].nome").value(startsWith("Aluna")));
        pedir(admin, HttpMethod.GET, "/contas/" + titular.getId(), null)
                .andExpect(jsonPath("$.historico[*].acao").value(hasItems("GRUPO_ENTRAR", "GRUPO_REMOVER", "GRUPO_SAIR", "GRUPO_CODIGO")));

        // Sem a liberação do titular, os membros ficam no grupo sem os benefícios.
        pedir(admin, HttpMethod.POST, "/contas/" + titular.getId() + "/liberacoes/" + liberacao + "/revogar", "{\"motivo\":\"Fim\"}")
                .andExpect(status().isOk());
        pedir(turma.get(5), HttpMethod.GET, "/me", null).andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("GRATUITO")));
        pedir(turma.get(5), HttpMethod.GET, "/me/grupo", null).andExpect(jsonPath("$.vigente").value(false));
        entrar(turma.get(3), novo).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("não está valendo")));
        liberar(titular, plano);
        pedir(turma.get(5), HttpMethod.GET, "/me", null).andExpect(jsonPath(SIMULADOS + ".origem.tipo").value(contains("GRUPO")));
    }

    @Test
    void soAlunoUsaOGrupoESoAdministracaoVeAFicha() throws Exception {
        User professor = conta(RoleEnum.PROFESSOR);
        pedir(professor, HttpMethod.GET, "/me/grupo", null).andExpect(status().isForbidden());
        pedir(admin, HttpMethod.GET, "/me/grupo", null).andExpect(status().isForbidden());
        pedir(turma.getFirst(), HttpMethod.GET, "/contas/" + turma.getFirst().getId() + "/grupo", null).andExpect(status().isForbidden());
        pedir(admin, HttpMethod.GET, "/contas/" + turma.getFirst().getId() + "/grupo", null).andExpect(status().isNoContent());
        entrar(turma.getFirst(), "123").andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(containsString("8 letras")));

        // Plano em grupo de professor é recusado.
        String lista = ler(pedir(admin, HttpMethod.GET, "/planos", null));
        int gratuitoDoProfessor = JsonPath.<List<Integer>>read(lista, "$[?(@.publico=='PROFESSOR' && @.gratuito==true)].id").getFirst();
        Map<String, Object> atual = JsonPath.<List<Map<String, Object>>>read(lista, "$[?(@.id==" + gratuitoDoProfessor + ")]").getFirst();
        pedir(admin, HttpMethod.PUT, "/planos/" + gratuitoDoProfessor, """
                {"nome":"%s","descricao":"","ativo":true,"grupo":true,"revisao":%s,"beneficios":[{"recurso":"PROVA_TURMA","modo":"LIVRE"},{"recurso":"TURMA","modo":"LIVRE"}],"segmentos":[1]}
                """.formatted(atual.get("nome"), atual.get("revisao"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("em grupo")));
    }
}
