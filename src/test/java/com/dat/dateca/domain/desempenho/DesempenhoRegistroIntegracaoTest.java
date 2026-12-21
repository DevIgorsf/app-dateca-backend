package com.dat.dateca.domain.desempenho;

import com.dat.dateca.Contas;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.question.*;
import com.dat.dateca.domain.user.*;
import com.dat.dateca.domain.simulado.SimuladoService;
import com.dat.dateca.domain.caderno.CadernoService;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.dat.dateca.domain.question.QuestionService;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Usa o MySQL do perfil dev, como os demais testes de integração; cada teste é desfeito no fim. */
@SpringBootTest
@Transactional
class DesempenhoRegistroIntegracaoTest {

    @Autowired ProvaService provaService;

    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired ProvaSubmissaoRepository submissoes;
    @Autowired StudentRepository alunos;
    @Autowired DesempenhoService desempenhoService;
    @Autowired com.dat.dateca.avaliacoes.contracts.EntregasDeProva entregas;
    @Autowired DesempenhoQuestaoRepository desempenho;
    @Autowired EntityManager em;
    @Autowired QuestionService quiz;
    @Autowired BancoEditorialService editorial;
    @Autowired QuestaoBancoService banco;
    @Autowired SimuladoService simulados;
    @Autowired DesempenhoConsultaService consulta;
    @Autowired TaxonomiaService taxonomia;
    @Autowired CadernoService caderno;

    @Test
    void taxonomiaUnificaBuscaPraticaECadernoSemAlterarOSnapshot() {
        var admin=new User(1L,"admin","teste",RoleEnum.ADMIN);
        var aluno=alunos.save(new Student(new StudentCadastro(990000777L,"Taxonomia","1","tax@example.org")));
        var form=new ProvaForm("Prova C4",null,"Original",PointsEnum.EASY,null,
                List.of(new ProvaQuestaoForm("C4","a","b","c","d","e",'A',null)),
                null,null,null,null,VisibilidadeProva.TODOS,null);
        var oficial=new Prova(form,UUID.randomUUID(),true);
        oficial.tornarOficial();
        var prova=provas.saveAndFlush(oficial);
        var id=prova.getQuestoes().getFirst().getId().toString();
        editorial.salvar(Contas.de(admin),List.of(id),new BancoEditorialService.Ficha("Medicina","Clínica","HAS",null,null),false);
        tentativas.responder(prova.getId(),new ProvaResponderForm(List.of()),aluno.getId());
        em.flush();
        em.clear();
        var sub=submissoes.findByProva_IdAndStudentId(prova.getId(),aluno.getId()).orElseThrow();
        var linha=desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA,sub.getId()).getFirst();
        assertThat(linha.getClassificacaoVersao()).isPositive();
        assertThat(linha.getTopico()).isEqualTo("HAS");
        assertThat(linha.getDisciplina()).isEqualTo("Medicina");
        long origem=linha.getAssuntoId();
        taxonomia.criar(Contas.de(admin),new TaxonomiaService.Cadastro(TaxonomiaService.Nivel.ASSUNTO,"Hipertensão"));
        long destino=taxonomia.catalogo(Contas.de(admin)).termos().stream().filter(t->t.nome().equals("Hipertensão")).findFirst().orElseThrow().id();
        var previa=taxonomia.simular(Contas.de(admin),origem,destino);
        assertThat(previa.respostas()).isOne();
        taxonomia.nome(Contas.de(admin),destino,"Hipertensão arterial",true);
        assertThatThrownBy(()->taxonomia.mesclar(Contas.de(admin),previa)).isInstanceOf(com.dat.dateca.domain.question.QuestaoConflitoException.class);
        taxonomia.mesclar(Contas.de(admin),taxonomia.simular(Contas.de(admin),origem,destino));
        em.clear();
        assertThat(banco.listar(Contas.de(admin),0,10,"padrao,desc","HAS","Medicina","","PROVA", "").content())
                .anyMatch(q->q.id().equals(id) && q.ficha().assunto().equals("Hipertensão arterial"));
        assertThat(simulados.opcoes(aluno.getId(),new com.dat.dateca.domain.simulado.FiltroSimulado("Medicina",null,null,null,null,null)).assuntos()).anyMatch(t->t.nome().equals("Hipertensão arterial"));
        assertThat(caderno.listar(aluno.getId(),"Hipertensão arterial").ativos()).isOne();
        assertThat(consulta.evolucaoDoAluno(aluno.getId(),4).topicos().getFirst().topico()).isEqualTo("HAS");
        assertThat(consulta.evolucaoDoAluno(aluno.getId(),4,true).topicos().getFirst().topico()).isEqualTo("Hipertensão arterial");
        assertThat(consulta.evolucaoDaTurma(Contas.de(admin),4,prova.getId(),"Medicina",true).totais().respondidas()).isOne();
        assertThatThrownBy(()->taxonomia.catalogo(Contas.de(new User(2L,"docente","teste",RoleEnum.PROFESSOR))))
                .isInstanceOf(com.dat.dateca.domain.question.QuestaoAcessoNegadoException.class);
    }

    @Test
    void responderProvaGravaODesempenhoNaMesmaTransacaoEUmaVezSo() {
        Student aluno = alunos.save(new Student(new StudentCadastro(990000501L, "Desempenho", "1", "d@example.org")));
        var questoes = List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", "e", 'B', null));
        var form = new ProvaForm("Prova", null, "Álgebra", PointsEnum.EASY, null, questoes,
                null, null, null, null, VisibilidadeProva.TODOS, null);
        Prova prova = provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
        UUID q1 = prova.getQuestoes().get(0).getId();

        tentativas.responder(prova.getId(),
                new ProvaResponderForm(List.of(new ProvaRespostaForm(q1, 'A'))), aluno.getId());
        em.flush();
        em.clear();

        var submissao = submissoes.findAll().stream()
                .filter(s -> s.getStudentId().equals(aluno.getId())).findFirst().orElseThrow();
        var linhas = desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao.getId());
        assertThat(linhas).hasSize(2);
        assertThat(linhas).filteredOn(DesempenhoQuestao::isAcertou).singleElement()
                .extracting(DesempenhoQuestao::getProvaQuestaoId).isEqualTo(q1);
        assertThat(linhas).allMatch(l -> l.getTopico().equals("Álgebra"));

        assertThat(desempenhoService.registrarEntrega(entregas.entrega(submissao.getId()).orElseThrow())).isZero();
        em.flush();
        assertThat(desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao.getId())).hasSize(2);
    }

    @Test
    void quizComQuestaoDeProvaGravaUmaLinhaPorRespostaSoParaAlunos() {
        Student aluno = alunos.save(new Student(new StudentCadastro(990000502L, "Quiz", "1", "q@example.org")));
        var conta = new com.dat.dateca.domain.user.User(null, aluno.getRegistrationNumber().toString(), "teste",
                com.dat.dateca.domain.user.RoleEnum.STUDENT);
        em.persist(conta);
        aluno.vincular(conta.getId());
        var form = new ProvaForm("Prova", null, "Geometria", PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'C', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        var oficial = new Prova(form, UUID.randomUUID(), true);
        oficial.tornarOficial();
        UUID questao = provas.saveAndFlush(oficial).getQuestoes().getFirst().getId();

        quiz.answerQuestion(questao.toString(), "c", Contas.de(conta));
        quiz.answerQuestion(questao.toString(), "A", Contas.de(conta));
        quiz.answerQuestion(questao.toString(), "C", new com.dat.dateca.identidade.contracts.ContaAutenticada(1L, com.dat.dateca.identidade.contracts.Papel.ADMIN));
        em.flush();

        var linhas = desempenho.findAll().stream()
                .filter(l -> l.getProvaQuestaoId().equals(questao)).toList();
        assertThat(linhas).hasSize(2).allSatisfy(l -> {
            assertThat(l.getFonte()).isEqualTo(FonteDesempenho.QUIZ);
            assertThat(l.getStudentId()).isEqualTo(aluno.getId());
            assertThat(l.getTopico()).isEqualTo("Geometria");
        });
        assertThat(linhas).extracting(DesempenhoQuestao::isAcertou).containsExactlyInAnyOrder(true, false);
    }
}
