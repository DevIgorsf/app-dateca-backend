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
import java.util.regex.Pattern;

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
    @Autowired EntityManager em;

    @Test
    void cadastroCriaOLoginDoProfessorEEnviaASenhaPorEmail() {
        long matricula = matricula();

        var criado = professores.createProfessor(new ProfessorCreate(matricula, "Maria", "3599999", "maria@example.org"));

        assertThat(criado.id()).isNotNull();
        assertThat(criado.name()).isEqualTo("Maria");
        var usuario = (User) usuarios.findByLogin(String.valueOf(matricula));
        assertThat(usuario.getRoles()).isEqualTo(RoleEnum.PROFESSOR);

        var texto = ArgumentCaptor.forClass(String.class);
        verify(email).sendSimpleMessage(eq("maria@example.org"), eq("Você foi cadastrado no dateca"), texto.capture());
        var senha = Pattern.compile("a senha (\\S+)").matcher(texto.getValue());
        assertThat(senha.find()).isTrue();
        // A senha do e-mail é a que foi gravada, com hash.
        assertThat(usuario.getPassword()).isNotEqualTo(senha.group(1));
        assertThat(BCRYPT.matches(senha.group(1), usuario.getPassword())).isTrue();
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

        professores.updatePassword(String.valueOf(matricula), "nova-senha-segura");

        var usuario = (User) usuarios.findByLogin(String.valueOf(matricula));
        assertThat(BCRYPT.matches("nova-senha-segura", usuario.getPassword())).isTrue();
    }

    @Test
    void exclusaoEBuscaDeProfessorInexistente() {
        var criado = professores.createProfessor(new ProfessorCreate(matricula(), "Maria", null, "maria@example.org"));

        professores.deleteProfessor(criado.id());
        em.flush();

        assertThatThrownBy(() -> professores.getProfessor(criado.id())).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> professores.updateProfessor(criado.id(), new ProfessorUpdate(null, "X", null, null)))
                .isInstanceOf(EntityNotFoundException.class);
    }

    private static long matricula() {
        return ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
    }
}
