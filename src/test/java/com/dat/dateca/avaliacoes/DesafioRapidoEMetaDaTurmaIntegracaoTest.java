package com.dat.dateca.avaliacoes;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.avaliacoes.application.DesafioRapido;
import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.gamificacao.application.MetaDaTurma;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** G3: desafio rápido entre amigos e meta coletiva da turma. */
@SpringBootTest
@Transactional
class DesafioRapidoEMetaDaTurmaIntegracaoTest {
    @Autowired DesafioRapido desafios;
    @Autowired MetaDaTurma metas;
    @Autowired GestaoDeTurmas turmas;
    @Autowired AplicacaoTurma aplicacoes;
    @Autowired TentativasProva tentativas;
    @Autowired ProvaService provaService;
    @Autowired ProvaRepository provas;
    @Autowired FriendshipRepository amizades;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);

    @Test
    void desafioRapidoSorteiaDoBancoEOAutorRespondeJunto() {
        bancoOficial(10);
        var autora = aluno(1, "Autora");
        var amiga = aluno(2, "Amiga");
        var estranho = aluno(3, "Estranho");
        var amizade = new Friendship(autora.aluno().getId(), amiga.aluno().getId());
        amizade.accept();
        amizades.save(amizade);

        assertThatThrownBy(() -> desafios.criar(autora.conta(), new DesafioRapido.Pedido(7)))
                .isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> desafios.criar(docente(), null)).isInstanceOf(ProvaAccessDeniedException.class);

        var criado = desafios.criar(autora.conta(), new DesafioRapido.Pedido(5));
        em.flush();
        assertThat(criado.questoes()).isEqualTo(5);
        assertThat(criado.minutos()).isEqualTo(10);
        assertThat(criado.encerramento()).isEqualTo(LocalDate.now(clock).plusDays(7));
        Prova prova = provas.findById(criado.id()).orElseThrow();
        assertThat(prova.isSorteada()).isTrue();
        assertThat(prova.isDeAluno()).isTrue();
        assertThat(prova.getVisibilidade()).isEqualTo(VisibilidadeProva.AMIGOS);
        assertThat(prova.getQuestoes()).hasSize(5);
        assertThat(provaService.listarMinhas(autora.aluno().getId()))
                .filteredOn(p -> p.id().equals(criado.id())).singleElement()
                .satisfies(p -> assertThat(p.sorteada()).isTrue());

        var daAutora = tentativas.iniciar(criado.id(), autora.aluno().getId());
        assertThat(daAutora.tentativa()).as("o tempo da autora começou na criação").isNotNull();
        tentativas.responder(criado.id(), new ProvaResponderForm(daAutora.questoes().stream()
                .map(q -> new ProvaRespostaForm(q.id(), 'A')).toList()), autora.aluno().getId());
        var daAmiga = tentativas.iniciar(criado.id(), amiga.aluno().getId());
        assertThat(daAmiga.questoes()).hasSize(5);
        assertThatThrownBy(() -> tentativas.iniciar(criado.id(), estranho.aluno().getId()))
                .isInstanceOf(ProvaAccessDeniedException.class);
    }

    @Test
    void metaDaTurmaTemPadraoPorAlunoEOProfessorDefine() {
        var dono = docente();
        var turma = turmas.criar(dono, new GestaoDeTurmas.Cadastro("Meta", "Clínica", "2027")).id();
        turmas.convite(dono, turma, LocalDate.now(clock).plusDays(1));
        var codigo = UUID.fromString(aplicacoes.detalhe(dono, turma).turma().convite());
        var ana = aluno(11, "Ana");
        var bia = aluno(12, "Bia");
        var fora = aluno(13, "Fora");
        turmas.entrar(ana.conta(), codigo);
        turmas.entrar(bia.conta(), codigo);
        em.flush();

        var padrao = metas.doDocente(dono, turma);
        assertThat(padrao.definida()).isFalse();
        assertThat(padrao.alunos()).isEqualTo(2);
        assertThat(padrao.questoes()).isEqualTo(2 * MetaDaTurma.POR_ALUNO);
        assertThat(padrao.feitas()).isZero();

        assertThatThrownBy(() -> metas.definir(dono, turma, 0)).isInstanceOf(RequisicaoInvalidaException.class);
        assertThatThrownBy(() -> metas.definir(docente(), turma, 50)).isInstanceOf(AcessoNegadoException.class);
        var definida = metas.definir(dono, turma, 120);
        assertThat(definida.questoes()).isEqualTo(120);
        assertThat(definida.definida()).isTrue();
        assertThat(metas.definir(dono, turma, 80).questoes()).as("definir de novo troca a meta").isEqualTo(80);

        assertThat(metas.doAluno(ana.conta(), turma).questoes()).isEqualTo(80);
        assertThatThrownBy(() -> metas.doAluno(fora.conta(), turma)).isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> metas.doAluno(dono, turma)).isInstanceOf(AcessoNegadoException.class);
    }

    private record Perfil(ContaAutenticada conta, Student aluno) {
    }

    private void bancoOficial(int questoes) {
        var hoje = LocalDate.now(clock);
        var form = new ProvaForm("Banco do desafio " + base, null, "Clínica", PointsEnum.EASY, null,
                IntStream.range(0, questoes)
                        .mapToObj(i -> new ProvaQuestaoForm("Questão " + base + "-" + i, "a", "b", "c", "d", "e", 'A', null))
                        .toList(),
                hoje.minusDays(10), null, hoje.minusDays(1), null, VisibilidadeProva.TODOS, null, null, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        provas.saveAndFlush(prova);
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
}
