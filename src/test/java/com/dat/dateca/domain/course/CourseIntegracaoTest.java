package com.dat.dateca.domain.course;

import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class CourseIntegracaoTest {
    @Autowired CourseService materias;
    @Autowired EntityManager em;

    @Test
    void cadastraEBuscaAMateriaComSeusProfessores() {
        var professor = professor("Maria");

        var criada = materias.createCourse(new CourseForm(null, codigo(), "Redes", 3, List.of(professor)));

        var buscada = materias.getCourse(criada.id());
        assertThat(buscada.name()).isEqualTo("Redes");
        assertThat(buscada.semester()).isEqualTo(3);
        assertThat(buscada.professorList()).extracting(p -> p.name()).containsExactly("Maria");
    }

    @Test
    void atualizaSoOsCamposInformados() {
        var criada = materias.createCourse(new CourseForm(null, codigo(), "Redes", 3, List.of(professor("Maria"))));

        var atualizada = materias.updateCourse(criada.id(), new CourseUpdate(null, "Redes de Computadores", 4, null));

        assertThat(atualizada.name()).isEqualTo("Redes de Computadores");
        assertThat(atualizada.code()).isEqualTo(criada.code());
        assertThat(atualizada.semester()).isEqualTo(4);
        // Sem lista de professores na atualização, os atuais ficam.
        assertThat(atualizada.professorList()).extracting(p -> p.name()).containsExactly("Maria");
    }

    @Test
    void trocaOsProfessoresQuandoAListaVemPreenchida() {
        var criada = materias.createCourse(new CourseForm(null, codigo(), "Redes", 3, List.of(professor("Maria"))));

        var atualizada = materias.updateCourse(criada.id(), new CourseUpdate(null, null, 3, List.of(professor("João"))));

        assertThat(atualizada.professorList()).extracting(p -> p.name()).containsExactly("João");
    }

    @Test
    void listaAsMateriasDoProfessorPeloVinculo() {
        var maria = professor("Maria");
        var conta = new com.dat.dateca.domain.user.User(null, maria.getRegistrationNumber().toString(), "teste",
                com.dat.dateca.domain.user.RoleEnum.PROFESSOR);
        em.persist(conta);
        maria.vincular(conta);
        materias.createCourse(new CourseForm(null, codigo(), "Redes", 3, List.of(maria)));
        materias.createCourse(new CourseForm(null, codigo(), "Algoritmos", 1, List.of(professor("João"))));
        em.flush();
        em.clear();

        var daMaria = materias.getCourseByProfessor(String.valueOf(maria.getRegistrationNumber()));

        assertThat(daMaria).extracting(CourseDTO::name).containsExactly("Redes");
    }

    @Test
    void materiaInexistente() {
        var criada = materias.createCourse(new CourseForm(null, codigo(), "Redes", 3, List.of()));
        materias.deleteCourse(criada.id());
        em.flush();

        assertThatThrownBy(() -> materias.getCourse(criada.id()))
                .isInstanceOf(EntityNotFoundException.class).hasMessage("Matéria não encontrada");
        assertThatThrownBy(() -> materias.updateCourse(criada.id(), new CourseUpdate(null, "X", 1, null)))
                .isInstanceOf(EntityNotFoundException.class).hasMessage("Matéria não encontrada");
    }

    private Professor professor(String nome) {
        var professor = new Professor(new ProfessorCreate(
                ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L), nome, null, nome + "@example.org"));
        em.persist(professor);
        return professor;
    }

    private static String codigo() {
        return "C" + ThreadLocalRandom.current().nextInt(1_000_000_000);
    }
}
