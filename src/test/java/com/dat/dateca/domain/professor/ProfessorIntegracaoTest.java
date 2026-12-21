package com.dat.dateca.domain.professor;

import com.dat.dateca.domain.email.EmailService;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ThreadLocalRandom;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@SpringBootTest
@Transactional
class ProfessorIntegracaoTest {
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    @MockitoBean EmailService email;
    @Autowired ProfessorService professores;
    @Autowired UserRepository usuarios;
    @Autowired com.dat.dateca.infra.security.SessionService sessions;

    @Test
    void cadastroEnviaConviteDeUsoUnicoSemSenha() {
        long matricula = matricula();

        var criado = professores.createProfessor(new ProfessorCreate(matricula, "Maria", "3599999", "maria@example.org"));

        assertThat(criado.id()).isNotNull();
        assertThat(criado.name()).isEqualTo("Maria");
        var usuario = (User) usuarios.findByLogin(String.valueOf(matricula));
        assertThat(usuario.getRoles()).isEqualTo(RoleEnum.PROFESSOR);

        var texto = ArgumentCaptor.forClass(String.class);
        verify(email).sendSimpleMessage(eq("maria@example.org"), eq("DATECA • Primeiro acesso"), texto.capture());
        assertThat(texto.getValue()).startsWith("Matrícula " + matricula + "\nDefina sua senha em até 24 horas pelo link de uso único.\n")
                .contains("/recuperar-senha#token=").doesNotContain(usuario.getPassword());
        assertThat(usuario.isEnabled()).isFalse();
        var token = texto.getValue().split("#token=")[1];
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        sessions.reset(token,"primeira-senha-segura");
        assertThat(usuario.isEnabled()).isTrue();
        assertThat(BCRYPT.matches("primeira-senha-segura",usuario.getPassword())).isTrue();
        assertThatThrownBy(() -> sessions.reset(token,"segunda-senha-segura"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void atualizaSoOsCamposInformados() {
        var criado = professores.createProfessor(new ProfessorCreate(matricula(), "Maria", "3599999", "maria@example.org"));

        var atualizado = professores.updateProfessor(criado.id(), new ProfessorUpdate(null, "Maria Souza", null, null));

        assertThat(atualizado.name()).isEqualTo("Maria Souza");
        assertThat(atualizado.email()).isEqualTo("maria@example.org");
        assertThat(atualizado.phone()).isEqualTo("3599999");
        assertThat(professores.getProfessor(criado.id()).name()).isEqualTo("Maria Souza");
    }

    @Test
    void trocaDeSenhaGravaONovoHash() {
        long matricula = matricula();
        professores.createProfessor(new ProfessorCreate(matricula, "Maria", null, "maria@example.org"));

        long conta = ((User) usuarios.findByLogin(String.valueOf(matricula))).getId();
        professores.updatePassword(conta, "nova-senha-segura");

        var usuario = (User) usuarios.findByLogin(String.valueOf(matricula));
        assertThat(BCRYPT.matches("nova-senha-segura", usuario.getPassword())).isTrue();
    }

    @Test
    void exclusaoEBuscaDeProfessorInexistente() {
        var criado = professores.createProfessor(new ProfessorCreate(matricula(), "Maria", null, "maria@example.org"));

        assertThatThrownBy(() -> professores.deleteProfessor(criado.id()))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(professores.getProfessor(criado.id())).isNotNull();
        assertThatThrownBy(() -> professores.updateProfessor(-1L, new ProfessorUpdate(null, "X", null, null)))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private static long matricula() {
        return ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
    }
}
