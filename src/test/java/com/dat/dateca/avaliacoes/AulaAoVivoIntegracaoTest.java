package com.dat.dateca.avaliacoes;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.avaliacoes.application.AulaAoVivo;
import com.dat.dateca.avaliacoes.application.PlanilhaDaTurma;
import com.dat.dateca.avaliacoes.application.RegistroAoVivo.Fase;
import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseForm;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.domain.question.QuestionMultipleChoice;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AulaAoVivoIntegracaoTest {
    @Autowired GestaoDeTurmas turmas;
    @Autowired AplicacaoTurma aplicacoes;
    @Autowired AulaAoVivo aulas;
    @Autowired PlanilhaDaTurma planilhas;
    @Autowired TentativasProva tentativas;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);

    @Test
    void conduzAulaComPlacarEGravaAsEntregasNoFim() {
        var dono = docente();
        var turma = turmas.criar(dono, new GestaoDeTurmas.Cadastro("A", "Clínica", "2027")).id();
        var codigo = convite(dono, turma);
        var ana = aluno(1, "Ana");
        var bia = aluno(2, "Bia");
        var caio = aluno(3, "Caio");
        for (var a : List.of(ana, bia, caio)) turmas.entrar(a.conta(), codigo);
        var prova = aplicacoes.publicar(dono, turma, pedido(dono,
                List.of(ana.aluno().getId(), bia.aluno().getId(), caio.aluno().getId()))).id();
        em.flush();

        var painel = aulas.iniciar(dono, turma, prova);
        assertThat(painel.fase()).isEqualTo(Fase.PERGUNTA);
        assertThat(painel.numero()).isEqualTo(1);
        assertThat(painel.total()).isEqualTo(2);
        assertThat(painel.convocados()).isEqualTo(3);
        assertThat(painel.gabarito()).isNull();
        assertThat(painel.questao().alternativas()).extracting(AulaAoVivo.Alternativa::letra).containsExactly('A', 'B');
        assertThat(painel.questao().alternativas()).allSatisfy(a -> assertThat(a.correta()).isNull());
        assertThatThrownBy(() -> aulas.iniciar(dono, turma, prova)).isInstanceOf(ProvaConflitoException.class);

        UUID q1 = painel.questao().id();
        aulas.responder(ana.conta(), painel.id(), q1, 'a');
        aulas.responder(bia.conta(), painel.id(), q1, 'B');
        assertThatThrownBy(() -> aulas.responder(ana.conta(), painel.id(), q1, 'B')).isInstanceOf(ProvaConflitoException.class);
        assertThatThrownBy(() -> aulas.responder(caio.conta(), painel.id(), UUID.randomUUID(), 'A'))
                .isInstanceOf(ProvaConflitoException.class);
        var vista = aulas.doAluno(ana.conta()).orElseThrow();
        assertThat(vista.minhaResposta()).isEqualTo('A');
        assertThat(vista.gabarito()).isNull();
        assertThat(vista.placar()).isEmpty();
        assertThat(aulas.atual(dono, turma).orElseThrow().responderam()).isEqualTo(2);

        bia.aluno().aparecerNoRanking(false);
        em.flush();
        var resultado = aulas.revelar(dono, turma, new AulaAoVivo.Avanco(1));
        assertThat(resultado.fase()).isEqualTo(Fase.RESULTADO);
        assertThat(resultado.gabarito()).isEqualTo('A');
        assertThat(resultado.questao().alternativas()).extracting(AulaAoVivo.Alternativa::marcacoes).containsExactly(1, 1);
        assertThat(resultado.questao().alternativas()).extracting(AulaAoVivo.Alternativa::correta).containsExactly(true, false);
        assertThat(resultado.placar()).extracting(AulaAoVivo.Colocacao::nome).containsExactly("Ana");
        assertThat(resultado.placar().getFirst().pontos()).isBetween(500, 1000);
        assertThat(aulas.revelar(dono, turma, new AulaAoVivo.Avanco(1)).faseDesde()).isEqualTo(resultado.faseDesde());
        assertThatThrownBy(() -> aulas.responder(caio.conta(), painel.id(), q1, 'A')).isInstanceOf(ProvaConflitoException.class);
        var daBia = aulas.doAluno(bia.conta()).orElseThrow();
        assertThat(daBia.acertou()).isFalse();
        assertThat(daBia.minhaPosicao()).isEqualTo(2);

        var segunda = aulas.proxima(dono, turma, new AulaAoVivo.Avanco(1));
        assertThat(segunda.numero()).isEqualTo(2);
        assertThat(aulas.proxima(dono, turma, new AulaAoVivo.Avanco(1)).numero()).isEqualTo(2);
        aulas.responder(ana.conta(), painel.id(), segunda.questao().id(), 'A');
        aulas.revelar(dono, turma, new AulaAoVivo.Avanco(2));
        assertThatThrownBy(() -> aulas.proxima(dono, turma, new AulaAoVivo.Avanco(2))).isInstanceOf(ProvaConflitoException.class);

        var fim = aulas.encerrar(dono, turma);
        assertThat(fim.fase()).isEqualTo(Fase.ENCERRADA);
        assertThat(fim.registradas()).isEqualTo(2);
        assertThat(aulas.atual(dono, turma)).isEmpty();
        em.flush();
        assertThat(tentativas.resultado(prova, ana.aluno().getId()).acertos()).isEqualTo(2);
        assertThat(tentativas.resultado(prova, bia.aluno().getId()).acertos()).isZero();
        assertThatThrownBy(() -> tentativas.resultado(prova, caio.aluno().getId()))
                .isInstanceOf(ProvaNaoEncontradaException.class);
        var final_ = aulas.doAluno(ana.conta()).orElseThrow();
        assertThat(final_.fase()).isEqualTo(Fase.ENCERRADA);
        assertThat(final_.minhaPosicao()).isOne();
        assertThatThrownBy(() -> aulas.encerrar(dono, turma)).isInstanceOf(ProvaConflitoException.class);

        var planilha = planilhas.gerar(dono, turma);
        assertThat(planilha.nome()).startsWith("turma-a-").endsWith(".csv");
        var linhas = planilha.conteudo().split("\r\n");
        assertThat(linhas[0]).startsWith("﻿Aluno;Avaliação").endsWith(";Entregas;Acertos;Questões entregues;Aproveitamento (%)");
        assertThat(linhas).contains("Ana;2 de 2;1;2;2;100,0", "Bia;0 de 2;1;0;2;0,0", "Caio;Pendente;0;0;0;");
        assertThatThrownBy(() -> planilhas.gerar(docente(), turma)).isInstanceOf(AcessoNegadoException.class);
    }

    private record Perfil(ContaAutenticada conta, Student aluno) {
    }

    private Perfil aluno(int n, String nome) {
        long login = base + n;
        var u = new User(null, String.valueOf(login), "teste", RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null, login, nome, null, null, 1, 0);
        s.vincular(u.getId());
        em.persist(s);
        em.flush();
        return new Perfil(Contas.de(u), s);
    }

    private ContaAutenticada docente() {
        var u = new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.PROFESSOR);
        em.persist(u);
        return Contas.de(u);
    }

    private UUID convite(ContaAutenticada docente, UUID turma) {
        turmas.convite(docente, turma, LocalDate.now(clock).plusDays(1));
        return UUID.fromString(aplicacoes.detalhe(docente, turma).turma().convite());
    }

    private AplicacaoTurma.Publicacao pedido(ContaAutenticada docente, List<UUID> ids) {
        var autor = new Professor(new ProfessorCreate(880000000L + docente.contaId(), "Docente", null, null));
        autor.vincular(docente.contaId());
        em.persist(autor);
        var curso = new Course(new CourseForm(null, UUID.randomUUID().toString(), "Clínica", 1, List.of()));
        em.persist(curso);
        var itens = new java.util.ArrayList<MontagemProvaService.Item>();
        for (int i = 0; i < 2; i++) {
            var q = new QuestionMultipleChoice("Pergunta " + i, PointsEnum.EASY, curso, autor, 'A', "Sim", "Não", null, null, null);
            em.persist(q);
            em.flush();
            itens.add(new MontagemProvaService.Item(OrigemQuestao.AVULSA, q.getId().toString()));
        }
        return new AplicacaoTurma.Publicacao(new MontagemProvaService.Pedido("Avaliação", "Clínica", PointsEnum.EASY,
                null, null, LocalDate.now(clock), false, false, itens), ids);
    }
}
