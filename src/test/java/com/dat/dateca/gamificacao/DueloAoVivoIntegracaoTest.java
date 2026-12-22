package com.dat.dateca.gamificacao;

import com.dat.dateca.Contas;
import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.gamificacao.application.DueloAoVivo;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Fase;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Pedido;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Resultado;
import com.dat.dateca.gamificacao.application.DueloAoVivo.Tela;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Convite, aceite, linha do tempo, pontos e resultado do duelo ao vivo. Desfeito no fim. */
@SpringBootTest
@Transactional
class DueloAoVivoIntegracaoTest {

    @Autowired DueloAoVivo duelos;
    @Autowired ProvaRepository provas;
    @Autowired FriendshipRepository amizades;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);
    private Perfil ana;
    private Perfil bia;

    private record Perfil(ContaAutenticada conta, Student aluno) {
    }

    @BeforeEach
    void preparar() {
        var prova = prova(5);
        db.update("update prova set segmento_id = ? where id = uuid_to_bin(?)", SegmentosDoBanco.PADRAO,
                prova.getId().toString());
        ana = aluno(1, "Ana Lima");
        bia = aluno(2, "Bia Souza");
        var amizade = new Friendship(ana.aluno().getId(), bia.aluno().getId());
        amizade.accept();
        amizades.save(amizade);
        em.flush();
        em.clear();
    }

    @Test
    void osDoisRespondemAoMesmoTempoEQuemSomaMaisVence() {
        Tela convite = duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), 5));
        assertThat(convite.fase()).isEqualTo(Fase.CONVITE);
        assertThat(convite.souDesafiante()).isTrue();
        assertThat(convite.oponente().nome()).isEqualTo("Bia Souza");
        assertThat(db.queryForObject("select count(*) from notificacao where destinatario_id = uuid_to_bin(?) "
                + "and tipo = 'DUELO_CONVITE'", Integer.class, bia.aluno().getId().toString())).isOne();
        assertThatThrownBy(() -> duelos.desafiar(bia.conta(), new Pedido(ana.aluno().getId(), 5)))
                .isInstanceOf(ConflitoException.class);
        assertThatThrownBy(() -> duelos.aceitar(ana.conta(), convite.id())).isInstanceOf(AcessoNegadoException.class);

        Tela aceito = duelos.aceitar(bia.conta(), convite.id());
        assertThat(aceito.fase()).isEqualTo(Fase.CONTAGEM);
        assertThat(aceito.restanteMs()).isBetween(1L, 5_000L);
        assertThatThrownBy(() -> duelos.responder(ana.conta(), convite.id(), 1, "A"))
                .isInstanceOf(ConflitoException.class);

        // A contagem passou e a primeira questão está há um segundo no ar.
        adiantar(convite.id(), 6);
        Tela pergunta = duelos.atual(ana.conta()).orElseThrow();
        assertThat(pergunta.fase()).isEqualTo(Fase.PERGUNTA);
        assertThat(pergunta.numero()).isEqualTo(1);
        assertThat(pergunta.gabarito()).isNull();
        char certa = gabarito(pergunta);
        char errada = certa == 'A' ? 'B' : 'A';

        Tela respondeu = duelos.responder(ana.conta(), convite.id(), 1, String.valueOf(certa));
        assertThat(respondeu.minhaResposta()).isEqualTo(certa);
        assertThat(respondeu.voce().pontos()).isZero();
        assertThatThrownBy(() -> duelos.responder(ana.conta(), convite.id(), 1, String.valueOf(certa)))
                .isInstanceOf(ConflitoException.class);
        Tela daBia = duelos.atual(bia.conta()).orElseThrow();
        assertThat(daBia.oponenteRespondeu()).isTrue();
        assertThat(daBia.oponente().pontos()).isZero();

        // A segunda resposta fecha a questão antes do tempo.
        Tela resultado = duelos.responder(bia.conta(), convite.id(), 1, String.valueOf(errada));
        assertThat(resultado.fase()).isEqualTo(Fase.RESULTADO);
        assertThat(resultado.acertei()).isFalse();
        assertThat(resultado.oponenteAcertou()).isTrue();
        assertThat(resultado.gabarito()).isEqualTo(certa);
        assertThat(resultado.oponente().pontos()).isBetween(900, 1000);
        assertThat(resultado.voce().pontos()).isZero();
        assertThatThrownBy(() -> duelos.responder(bia.conta(), convite.id(), 2, "A"))
                .isInstanceOf(ConflitoException.class);

        // As outras quatro passam sem resposta.
        adiantar(convite.id(), 600);
        Tela fim = duelos.atual(ana.conta()).orElseThrow();
        assertThat(fim.fase()).isEqualTo(Fase.ENCERRADO);
        assertThat(fim.resultado()).isEqualTo(Resultado.VITORIA);
        assertThat(fim.voce().acertos()).isEqualTo(1);
        assertThat(fim.confronto().vitorias()).isEqualTo(1);
        assertThat(fim.restanteMs()).isNull();
        var daPerdedora = duelos.atual(bia.conta()).orElseThrow();
        assertThat(daPerdedora.resultado()).isEqualTo(Resultado.DERROTA);
        assertThat(daPerdedora.confronto().derrotas()).isEqualTo(1);
        // A resposta também foi ao quiz e ao desempenho.
        assertThat(db.queryForObject("select count(*) from desempenho_questao where student_id = uuid_to_bin(?) "
                + "and fonte = 'QUIZ'", Integer.class, ana.aluno().getId().toString())).isOne();

        // Terminado, a revanche pode começar.
        assertThat(duelos.desafiar(bia.conta(), new Pedido(ana.aluno().getId(), 5)).fase()).isEqualTo(Fase.CONVITE);
    }

    @Test
    void conviteRecusadoCanceladoOuVencido() {
        assertThatThrownBy(() -> duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), 7)))
                .isInstanceOf(RequisicaoInvalidaException.class);
        var estranha = aluno(3, "Estranha");
        assertThatThrownBy(() -> duelos.desafiar(ana.conta(), new Pedido(estranha.aluno().getId(), 5)))
                .isInstanceOf(AcessoNegadoException.class);
        assertThat(duelos.atual(ana.conta())).isEmpty();

        UUID recusado = duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), null)).id();
        assertThatThrownBy(() -> duelos.recusar(ana.conta(), recusado)).isInstanceOf(AcessoNegadoException.class);
        assertThat(duelos.recusar(bia.conta(), recusado).fase()).isEqualTo(Fase.RECUSADO);
        assertThat(duelos.atual(ana.conta()).orElseThrow().fase()).isEqualTo(Fase.RECUSADO);
        assertThatThrownBy(() -> duelos.aceitar(bia.conta(), recusado)).isInstanceOf(ConflitoException.class);

        UUID cancelado = duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), 5)).id();
        assertThat(duelos.cancelar(ana.conta(), cancelado).fase()).isEqualTo(Fase.CANCELADO);

        UUID vencido = duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), 5)).id();
        db.update("update duelo set convite_ate = date_sub(convite_ate, interval 6 minute) where id = uuid_to_bin(?)",
                vencido.toString());
        assertThatThrownBy(() -> duelos.aceitar(bia.conta(), vencido)).isInstanceOf(ConflitoException.class);
        assertThat(duelos.atual(bia.conta()).orElseThrow().fase()).isEqualTo(Fase.EXPIRADO);
        assertThatThrownBy(() -> duelos.aceitar(estranha.conta(), vencido)).isInstanceOf(NaoEncontradoException.class);
        assertThat(duelos.desafiar(ana.conta(), new Pedido(bia.aluno().getId(), 5)).fase()).isEqualTo(Fase.CONVITE);
    }

    /** Leva o duelo {@code segundos} para o futuro, recuando o início. */
    private void adiantar(UUID duelo, int segundos) {
        db.update("update duelo set inicio = date_sub(inicio, interval ? second) where id = uuid_to_bin(?)",
                segundos, duelo.toString());
    }

    private char gabarito(Tela tela) {
        UUID questao = UUID.fromString(tela.questao().id().toString());
        return Character.toUpperCase(em.find(ProvaQuestao.class, questao).getCorrectAnswer());
    }

    private Perfil aluno(int ordem, String nome) {
        long login = base + ordem;
        var u = new User(null, String.valueOf(login), "teste", RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null, login, nome, null, null, 1, 0);
        s.vincular(u.getId());
        em.persist(s);
        em.flush();
        return new Perfil(Contas.de(u), s);
    }

    /** Prova oficial com gabarito A, para o quiz ter questões. */
    private Prova prova(int questoes) {
        var lista = IntStream.range(0, questoes)
                .mapToObj(i -> new ProvaQuestaoForm("Duelo Q" + i, "a", "b", "c", "d", "e", 'A', null)).toList();
        var form = new ProvaForm("Prova do duelo", null, "Duelo", PointsEnum.EASY, null, lista, null, null,
                null, null, VisibilidadeProva.TODOS, null, null, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        return provas.saveAndFlush(prova);
    }
}
