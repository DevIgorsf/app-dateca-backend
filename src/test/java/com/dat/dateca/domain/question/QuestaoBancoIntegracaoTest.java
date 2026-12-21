package com.dat.dateca.domain.question;

import com.dat.dateca.Contas;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseForm;
import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class QuestaoBancoIntegracaoTest {
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Autowired QuestaoBancoService banco;
    @Autowired ProvaRepository provas;
    @Autowired EntityManager em;
    @Autowired com.dat.dateca.avaliacoes.contracts.QuestoesAplicadas questoesAplicadas;
    @Autowired BancoEditorialService editorial;

    @Test
    void classificacaoEmLotePreservaResolucaoEComparaApenasOutrasProvas() {
        var admin = usuario(RoleEnum.ADMIN, 1L);
        var primeira = prova("Banco", PointsEnum.EASY, null);
        var segunda = prova("Banco dois", PointsEnum.EASY, null);
        String id = primeira.getQuestoes().getFirst().getId().toString();
        String outra = segunda.getQuestoes().getFirst().getId().toString();
        editorial.salvar(Contas.de(admin), List.of(id), new BancoEditorialService.Ficha("", "", "", "Explicação", "Livro"), false);
        editorial.salvar(Contas.de(admin), List.of(id, outra),
                new BancoEditorialService.Ficha("Medicina", "Clínica", "Cardiologia", null, null), true);
        var linhas = banco.listar(Contas.de(admin), 0, 100, "padrao,desc", "Cardiologia", "", "", "").content();
        assertThat(linha(linhas, id).ficha().resolucao()).isEqualTo("Explicação");
        assertThat(linha(linhas, outra).ficha().especialidade()).isEqualTo("Clínica");
        assertThat(editorial.comentarios(List.of(id)).get(id)).contains("Livro");
        var iguais = editorial.semelhantes(Contas.de(admin), " q1 ", primeira.getId().toString());
        assertThat(iguais).extracting(BancoEditorialService.Candidato::id).contains(outra).doesNotContain(id);
        assertThatThrownBy(() -> editorial.salvar(Contas.de(usuario(RoleEnum.PROFESSOR, 2L)), List.of(id),
                linha(linhas, id).ficha(), false)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void calibraAvulsasPeloQuizEQuestoesDeProvaPeloDesempenhoSemContarRevisoes() {
        var curso = new Course(new CourseForm(null, "RED", "Redes", 1, List.of()));
        em.persist(curso);
        var facil = avulsa("Avulsa fácil", PointsEnum.HARD, curso);
        var poucas = avulsa("Avulsa com poucas respostas", PointsEnum.REGULAR, curso);
        responderAvulsa(facil, 10, 9);
        responderAvulsa(poucas, 3, 0);

        var prova = prova("Banco de dados", PointsEnum.EASY, null);
        var questao = prova.getQuestoes().getFirst();
        for (int i = 0; i < 10; i++) {
            registrar(questao, i < 2 ? 'A' : 'B', FonteDesempenho.PROVA);
        }
        // Revisões acertadas não podem puxar a questão para "fácil".
        for (int i = 0; i < 10; i++) {
            registrar(questao, 'A', FonteDesempenho.REVISAO);
        }
        em.flush();

        var lista = banco.listar(com.dat.dateca.Contas.de(usuario(RoleEnum.ADMIN, 1L)), 0, 100, "padrao,desc", "", "", "", "").content();

        var pagina = banco.listar(com.dat.dateca.Contas.de(usuario(RoleEnum.ADMIN, 1L)), 0, 1, "taxaAcerto,desc", "facil", "Redes", "Fácil", "AVULSA");
        assertThat(pagina.totalElements()).isEqualTo(1);
        assertThat(pagina.content()).extracting(QuestaoBancoDTO::id).containsExactly(facil.getId().toString());
        var segunda = banco.listar(com.dat.dateca.Contas.de(usuario(RoleEnum.ADMIN, 1L)), 1, 1, "numero,asc", "", "Redes", "", "AVULSA");
        assertThat(segunda.totalElements()).isEqualTo(2);
        assertThat(segunda.content()).extracting(QuestaoBancoDTO::id).containsExactly(poucas.getId().toString());
        var linhaFacil = linha(lista, facil.getId().toString());
        assertThat(linhaFacil.origem()).isEqualTo(OrigemQuestao.AVULSA);
        assertThat(linhaFacil.materia()).isEqualTo("Redes");
        assertThat(linhaFacil.dificuldadeDeclarada()).isEqualTo("Difícil");
        assertThat(linhaFacil.dificuldadeCalibrada()).isEqualTo("Fácil");
        assertThat(linhaFacil.dificuldadeEfetiva()).isEqualTo("Fácil");
        assertThat(linhaFacil.taxaAcerto()).isEqualTo(0.9);

        var linhaPoucas = linha(lista, poucas.getId().toString());
        assertThat(linhaPoucas.respostas()).isEqualTo(3);
        assertThat(linhaPoucas.dificuldadeCalibrada()).isNull();
        assertThat(linhaPoucas.dificuldadeEfetiva()).isEqualTo("Médio");

        var linhaProva = linha(lista, questao.getId().toString());
        assertThat(linhaProva.origem()).isEqualTo(OrigemQuestao.PROVA);
        assertThat(linhaProva.provaId()).isEqualTo(prova.getId());
        assertThat(linhaProva.numero()).isEqualTo(1);
        assertThat(linhaProva.materia()).isEqualTo("Banco de dados");
        assertThat(linhaProva.respostas()).isEqualTo(10);
        assertThat(linhaProva.acertos()).isEqualTo(2);
        assertThat(linhaProva.dificuldadeDeclarada()).isEqualTo("Fácil");
        assertThat(linhaProva.dificuldadeEfetiva()).isEqualTo("Difícil");
    }

    @Test
    void professorVeAvulsasESoAsProvasQueImportou() {
        var curso = new Course(new CourseForm(null, "ALG", "Algoritmos", 1, List.of()));
        em.persist(curso);
        var questaoAvulsa = avulsa("Avulsa", PointsEnum.EASY, curso);
        var daProfessora = prova("Própria", PointsEnum.EASY, 77L);
        var deOutro = prova("De outro", PointsEnum.EASY, 88L);
        em.flush();

        var ids = banco.listar(com.dat.dateca.Contas.de(usuario(RoleEnum.PROFESSOR, 77L)), 0, 100, "padrao,desc", "", "", "", "").content().stream().map(QuestaoBancoDTO::id).toList();

        assertThat(ids).contains(questaoAvulsa.getId().toString(),
                daProfessora.getQuestoes().getFirst().getId().toString());
        assertThat(ids).doesNotContain(deOutro.getQuestoes().getFirst().getId().toString());
    }

    @Test
    void alunoNaoAcessaOBanco() {
        assertThatThrownBy(() -> banco.listar(com.dat.dateca.Contas.de(usuario(RoleEnum.STUDENT, 5L)), 0, 100, "padrao,desc", "", "", "", "").content())
                .isInstanceOf(AccessDeniedException.class);
    }

    private QuestionMultipleChoice avulsa(String enunciado, PointsEnum dificuldade, Course curso) {
        var questao = new QuestionMultipleChoice(enunciado, dificuldade, curso, null, 'A', "A", "B", "C", "D", "E");
        em.persist(questao);
        return questao;
    }

    private void responderAvulsa(QuestionMultipleChoice questao, int respostas, int acertos) {
        for (int i = 0; i < respostas; i++) {
            em.persist(new QuestionAnswerResult(questao, i < acertos));
        }
    }

    private Prova prova(String disciplina, PointsEnum dificuldade, Long importador) {
        var form = new ProvaForm("Prova " + disciplina, null, disciplina, dificuldade, null,
                List.of(new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        var prova = new Prova(form, UUID.randomUUID(), true);
        if (importador != null) {
            prova.registrarImportador(importador);
        }
        return provas.saveAndFlush(prova);
    }

    private void registrar(com.dat.dateca.domain.prova.ProvaQuestao questao, char letra, FonteDesempenho fonte) {
        em.persist(new DesempenhoQuestao(UUID.randomUUID(), questoesAplicadas.porId(questao.getId()).orElseThrow(), letra, fonte, UUID.randomUUID(), Instant.now(), FUSO));
    }

    private static QuestaoBancoDTO linha(List<QuestaoBancoDTO> lista, String id) {
        return lista.stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow();
    }

    private static User usuario(RoleEnum papel, Long id) {
        User usuario = new User();
        usuario.setId(id);
        usuario.setRoles(papel);
        return usuario;
    }
}
