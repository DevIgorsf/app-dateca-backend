package com.dat.dateca.domain.desempenho;

import com.dat.dateca.Contas;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Usa o MySQL do perfil dev; cada teste é desfeito no fim. Tópicos com sufixo aleatório isolam dos dados reais. */
@SpringBootTest
@Transactional
class DesempenhoConsultaIntegracaoTest {

    @Autowired DesempenhoConsultaService consulta;
    @Autowired ProvaService provaService;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired EntityManager em;

    private final String sufixo = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void alunoVeSoAsPropriasRespostasETurmaVeTodas() {
        Student ana = aluno(990000601L);
        Student bia = aluno(990000602L);
        Prova prova = prova("Álgebra " + sufixo, null);
        responder(prova, ana, 'A');
        responder(prova, bia, 'B');

        var daAna = topico(consulta.evolucaoDoAluno(ana.getId(), 4), "Álgebra " + sufixo);
        assertThat(daAna.total()).isEqualTo(1);
        assertThat(daAna.taxa()).isEqualTo(1.0);
        assertThat(daAna.alunos()).isEqualTo(1);

        var daTurma = topico(consulta.evolucaoDaTurma(com.dat.dateca.Contas.de(usuario(RoleEnum.ADMIN, 1L)), 4, prova.getId(), null),
                "Álgebra " + sufixo);
        assertThat(daTurma.total()).isEqualTo(2);
        assertThat(daTurma.taxa()).isEqualTo(0.5);
        assertThat(daTurma.alunos()).isEqualTo(2);
        assertThat(daTurma.semanas()).hasSize(4);
    }

    @Test
    void professorVeSoAsProvasQueImportou() {
        Student ana = aluno(990000603L);
        Prova dele = prova("Física " + sufixo, 777001L);
        Prova deOutro = prova("Química " + sufixo, 777002L);
        responder(dele, ana, 'A');
        responder(deOutro, ana, 'A');
        User professor = usuario(RoleEnum.PROFESSOR, 777001L);

        var evolucao = consulta.evolucaoDaTurma(Contas.de(professor), 4, null, null);

        assertThat(evolucao.topicos()).extracting(EvolucaoDTO.Topico::topico)
                .contains("Física " + sufixo).doesNotContain("Química " + sufixo);
        assertThat(consulta.provasDaTurma(Contas.de(professor))).extracting(ProvaFiltroDTO::id)
                .contains(dele.getId()).doesNotContain(deOutro.getId());
        assertThatThrownBy(() -> consulta.evolucaoDaTurma(Contas.de(professor), 4, deOutro.getId(), null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void professorSemProvasImportadasRecebeEvolucaoVazia() {
        var evolucao = consulta.evolucaoDaTurma(com.dat.dateca.Contas.de(usuario(RoleEnum.PROFESSOR, 777999L)), 4, null, null);

        assertThat(evolucao.topicos()).isEmpty();
    }

    @Test
    void recusaQuemNaoEhAlunoEPeriodoInvalido() {
        assertThatThrownBy(() -> consulta.evolucaoDoAluno(null, 4)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> consulta.evolucaoDaTurma(com.dat.dateca.Contas.de(usuario(RoleEnum.STUDENT, 1L)), 4, null, null))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> consulta.evolucaoDoAluno(aluno(990000604L).getId(), 53))
                .isInstanceOf(RequisicaoInvalidaException.class);
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno", "1", matricula + "@example.org")));
    }

    private Prova prova(String disciplina, Long importador) {
        var form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        Prova prova = new Prova(form, UUID.randomUUID(), true);
        if (importador != null) {
            prova.registrarImportador(importador);
        }
        return provas.saveAndFlush(prova);
    }

    private void responder(Prova prova, Student aluno, char letra) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(
                List.of(new ProvaRespostaForm(prova.getQuestoes().getFirst().getId(), letra))), aluno.getId());
        em.flush();
    }

    private static User usuario(RoleEnum papel, Long id) {
        User usuario = new User();
        usuario.setId(id);
        usuario.setRoles(papel);
        return usuario;
    }

    private static EvolucaoDTO.Topico topico(EvolucaoDTO evolucao, String nome) {
        return evolucao.topicos().stream().filter(t -> t.topico().equals(nome)).findFirst().orElseThrow();
    }
}
