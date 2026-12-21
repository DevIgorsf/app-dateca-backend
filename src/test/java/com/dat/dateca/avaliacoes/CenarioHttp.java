package com.dat.dateca.avaliacoes;

import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.infra.security.TokenService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * Requisições HTTP que confirmam as próprias transações, sem {@code @Transactional}. A limpeza apaga as linhas de
 * qualquer tabela que referenciem as provas, turmas, alunos e contas criados pelo teste.
 */
abstract class CenarioHttp {
    @Autowired WebApplicationContext contexto;
    @Autowired TokenService tokens;
    @Autowired TransactionTemplate transacao;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;

    MockMvc mvc;
    private final List<Long> contas = new ArrayList<>();
    private final List<UUID> perfis = new ArrayList<>();
    final List<UUID> turmasCriadas = new ArrayList<>();
    final List<UUID> provasCriadas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @AfterEach
    void limpar() {
        db.execute((ConnectionCallback<Void>) conexao -> {
            try (var sql = conexao.createStatement()) {
                sql.execute("set foreign_key_checks=0");
            }
            try {
                for (UUID turma : turmasCriadas) {
                    apagarPorColuna(conexao, "turma_id", turma);
                    apagar(conexao, "delete from turma where id=?", turma);
                }
                for (UUID prova : provasCriadas) {
                    apagar(conexao, "delete from prova_submissao_respostas where submissao_id in "
                            + "(select id from prova_submissao where prova_id=uuid_to_bin(?))", prova);
                    apagar(conexao, "delete from prova_tentativa_resposta where tentativa_id in "
                            + "(select id from prova_tentativa where prova_id=uuid_to_bin(?))", prova);
                    apagarPorColuna(conexao, "prova_id", prova);
                    apagar(conexao, "delete from prova where id=uuid_to_bin(?)", prova);
                }
                for (UUID perfil : perfis) {
                    for (String coluna : List.of("student_id", "aluno_id", "destinatario_id", "requester_id", "receiver_id")) {
                        apagarPorColuna(conexao, coluna, perfil);
                    }
                    apagar(conexao, "delete from student where id=uuid_to_bin(?)", perfil);
                }
                for (long conta : contas) {
                    try (var sql = conexao.prepareStatement("delete from professors where usuario_id=?")) {
                        sql.setLong(1, conta);
                        sql.executeUpdate();
                    }
                    try (var sql = conexao.prepareStatement("delete from usuarios where id=?")) {
                        sql.setLong(1, conta);
                        sql.executeUpdate();
                    }
                }
            } finally {
                try (var sql = conexao.createStatement()) {
                    sql.execute("set foreign_key_checks=1");
                }
            }
            return null;
        });
    }

    record Aluno(UUID perfil, String token) {}

    record Docente(long conta, String token) {}

    static MockHttpServletRequestBuilder autenticado(MockHttpServletRequestBuilder requisicao, String token) {
        return requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    Aluno aluno() {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        var perfil = transacao.execute(s -> {
            var conta = new User(null, String.valueOf(matricula), "senha-nao-usada", RoleEnum.STUDENT);
            em.persist(conta);
            contas.add(conta.getId());
            var aluno = new Student(null, matricula, "Aluno " + matricula, null, null, 1, 0);
            aluno.vincular(conta.getId());
            em.persist(aluno);
            return aluno;
        });
        perfis.add(perfil.getId());
        var conta = transacao.execute(s -> em.find(User.class, contas.getLast()));
        return new Aluno(perfil.getId(), tokens.gerarToken(conta));
    }

    Docente docente() {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        var conta = transacao.execute(s -> {
            var usuario = new User(null, String.valueOf(matricula), "senha-nao-usada", RoleEnum.PROFESSOR);
            em.persist(usuario);
            var perfil = new Professor(new ProfessorCreate(matricula, "Docente", null, "ar4@example.org"));
            perfil.vincular(usuario.getId());
            em.persist(perfil);
            return usuario;
        });
        contas.add(conta.getId());
        return new Docente(conta.getId(), tokens.gerarToken(conta));
    }

    private static void apagar(Connection conexao, String sql, UUID id) throws java.sql.SQLException {
        try (var comando = conexao.prepareStatement(sql)) {
            comando.setString(1, id.toString());
            comando.executeUpdate();
        }
    }

    /** Apaga de toda tabela do esquema com a coluna, guardada como binário ou como texto. */
    private static void apagarPorColuna(Connection conexao, String coluna, UUID id) throws java.sql.SQLException {
        var tabelas = new ArrayList<String[]>();
        try (var consulta = conexao.prepareStatement("select table_name, data_type from information_schema.columns "
                + "where table_schema=database() and column_name=?")) {
            consulta.setString(1, coluna);
            try (var linhas = consulta.executeQuery()) {
                while (linhas.next()) tabelas.add(new String[]{linhas.getString(1), linhas.getString(2)});
            }
        }
        for (String[] tabela : tabelas) {
            boolean binario = tabela[1].contains("binary");
            apagar(conexao, "delete from `" + tabela[0] + "` where `" + coluna + "`="
                    + (binario ? "uuid_to_bin(?)" : "?"), id);
        }
    }
}
