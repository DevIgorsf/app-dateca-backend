package com.dat.dateca.avaliacoes;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.avaliacoes.application.RegistroAplicacoes;
import com.dat.dateca.avaliacoes.application.RevisaoAtribuida;
import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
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
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** G4: do relatório da prova aplicada, o professor manda questões do tópico mais errado para quem errou. */
@SpringBootTest
@Transactional
class RevisaoAtribuidaIntegracaoTest {
    @Autowired GestaoDeTurmas turmas;
    @Autowired AplicacaoTurma aplicacoes;
    @Autowired RevisaoAtribuida revisoes;
    @Autowired RegistroAplicacoes registro;
    @Autowired TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);
    private final String tema = "Cardio " + UUID.randomUUID().toString().substring(0, 8);

    @Test
    void mandaQuestoesDoTopicoSoParaQuemErrou() {
        var dono = docente();
        var turma = turmas.criar(dono, new GestaoDeTurmas.Cadastro("Rev", "Clínica", "2027")).id();
        turmas.convite(dono, turma, LocalDate.now(clock).plusDays(1));
        var codigo = UUID.fromString(aplicacoes.detalhe(dono, turma).turma().convite());
        var ana = aluno(1, "Ana");
        var bia = aluno(2, "Bia");
        var caio = aluno(3, "Caio");
        for (var a : List.of(ana, bia, caio)) turmas.entrar(a.conta(), codigo);
        var banco = bancoOficial(6);
        var itens = banco.getQuestoes().subList(0, 2).stream()
                .map(q -> new MontagemProvaService.Item(OrigemQuestao.PROVA, q.getId().toString())).toList();
        var prova = aplicacoes.publicar(dono, turma, new AplicacaoTurma.Publicacao(new MontagemProvaService.Pedido(
                "Avaliação", tema, PointsEnum.EASY, null, null, LocalDate.now(clock).plusDays(3), false, false, itens),
                List.of(ana.aluno().getId(), bia.aluno().getId(), caio.aluno().getId()))).id();
        em.flush();
        responder(prova, ana, 'A', 'A');
        responder(prova, bia, 'A', 'B');
        em.flush();

        var analise = revisoes.topicos(dono, turma, prova);
        assertThat(analise.entregas()).isEqualTo(2);
        assertThat(analise.topicos()).singleElement().satisfies(t -> {
            assertThat(t.topico()).isEqualTo(tema);
            assertThat(t.questoes()).isEqualTo(2);
            assertThat(t.respostas()).isEqualTo(4);
            assertThat(t.erros()).isEqualTo(1);
            assertThat(t.taxaErro()).isEqualTo(25.0);
            assertThat(t.alunos()).as("só a Bia errou; o Caio não entregou").isEqualTo(1);
            assertThat(t.disponiveis()).isGreaterThanOrEqualTo(4);
        });

        assertThatThrownBy(() -> revisoes.enviar(dono, turma, prova, new RevisaoAtribuida.Pedido(tema, 7)))
                .isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> revisoes.enviar(dono, turma, prova, new RevisaoAtribuida.Pedido("Outro tema", 5)))
                .isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> revisoes.topicos(docente(), turma, prova)).isInstanceOf(AcessoNegadoException.class);

        var enviada = revisoes.enviar(dono, turma, prova, new RevisaoAtribuida.Pedido(tema, 5));
        em.flush();
        assertThat(enviada.titulo()).isEqualTo("Revisão · " + tema);
        assertThat(enviada.questoes()).isEqualTo(5);
        assertThat(enviada.alunos()).isEqualTo(1);
        assertThat(registro.aplicada(enviada.id(), turma)).isTrue();
        assertThat(registro.destinatarios(enviada.id())).containsExactly(bia.aluno().getId());
        Prova revisao = provas.findById(enviada.id()).orElseThrow();
        assertThat(revisao.getDuracaoMinutos()).isNull();
        assertThat(revisao.isGabaritoAoFinal()).isFalse();
        assertThat(revisao.getDataEncerramento()).isEqualTo(LocalDate.now(clock).plusDays(7));
        assertThat(aplicacoes.detalhe(dono, turma).aplicacoes()).extracting(AplicacaoTurma.Aplicacao::titulo)
                .contains("Revisão · " + tema);
    }

    private void responder(UUID prova, Perfil perfil, char primeira, char segunda) {
        var questoes = provas.findById(prova).orElseThrow().getQuestoes().stream().map(ProvaQuestao::getId).toList();
        tentativas.responder(prova, new ProvaResponderForm(List.of(new ProvaRespostaForm(questoes.get(0), primeira),
                new ProvaRespostaForm(questoes.get(1), segunda))), perfil.aluno().getId());
    }

    private record Perfil(ContaAutenticada conta, Student aluno) {
    }

    private Prova bancoOficial(int questoes) {
        var hoje = LocalDate.now(clock);
        var form = new ProvaForm("Banco " + tema, null, tema, PointsEnum.EASY, null,
                IntStream.range(0, questoes)
                        .mapToObj(i -> new ProvaQuestaoForm(tema + " questão " + i, "a", "b", "c", "d", "e", 'A', null))
                        .toList(),
                hoje.minusDays(10), null, hoje.minusDays(1), null, VisibilidadeProva.TODOS, null, null, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        return provas.saveAndFlush(prova);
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
