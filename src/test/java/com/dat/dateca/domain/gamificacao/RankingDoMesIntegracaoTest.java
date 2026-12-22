package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.GestaoDeTurmas;
import com.dat.dateca.avaliacoes.application.AplicacaoTurma;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.application.QuestaoDoDia;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentService;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pontos do mês, liga da turma, quem sai dos rankings e questão do dia. Cada teste é desfeito no fim. */
@SpringBootTest
@Transactional
class RankingDoMesIntegracaoTest {

    @Autowired GamificacaoService gamificacao;
    @Autowired StudentService estudantes;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired GestaoDeTurmas turmas;
    @Autowired AplicacaoTurma aplicacoes;
    @Autowired QuestaoDoDia questaoDoDia;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);
    private final String disciplina = "Pontos " + UUID.randomUUID().toString().substring(0, 8);

    @Test
    void mesContaSoAPrimeiraRespostaRevisoesEDiasSemProvasDeAlunosNemGabaritoRetido() {
        var ana = aluno(1, "Ana");
        Prova oficial = prova(3, true, false);
        responder(oficial, ana.aluno(), 'A', 'A', 'B');
        responder(prova(2, false, false), ana.aluno(), 'A', 'A');
        responder(prova(2, true, true), ana.aluno(), 'A', 'A');
        em.flush();
        LocalDate hoje = LocalDate.now(clock);
        var q0 = oficial.getQuestoes().getFirst().getId();
        copiar(ana.aluno(), q0, "PROVA", true, hoje.withDayOfMonth(1).minusDays(1));
        copiar(ana.aluno(), q0, "REVISAO", true, hoje);
        copiar(ana.aluno(), q0, "REVISAO", false, hoje);

        var voce = gamificacao.rankingDoMes(ana.aluno().getId()).voce();

        // Q0 já tinha sido respondida no mês passado: sobram Q1 certa e Q2 errada.
        assertThat(voce.primeiras()).isEqualTo(2);
        assertThat(voce.acertosDePrimeira()).isEqualTo(1);
        assertThat(voce.revisoes()).isEqualTo(2);
        assertThat(voce.dias()).isEqualTo(1);
        assertThat(voce.pontos()).isEqualTo(10 + 3 + 4 + 1 + 5);
        assertThat(voce.voce()).isTrue();
        assertThat(gamificacao.rankingDoMes(ana.aluno().getId()).inicio()).isEqualTo(hoje.withDayOfMonth(1));
        assertThatThrownBy(() -> gamificacao.rankingDoMes(null)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void quemSaiDoRankingSomeDoMesEDaLigaMasContinuaVendoAPropriaPosicao() {
        var dono = docente();
        var turma = turmas.criar(dono, new GestaoDeTurmas.Cadastro("A", disciplina, "2027")).id();
        var codigo = convite(dono, turma);
        var ana = aluno(1, "Ana");
        var bia = aluno(2, "Bia");
        var caio = aluno(3, "Caio");
        var fora = aluno(4, "Fora");
        for (var a : List.of(ana, bia, caio)) turmas.entrar(a.conta(), codigo);
        Prova oficial = prova(2, true, false);
        responder(oficial, ana.aluno(), 'A', 'B');
        responder(oficial, bia.aluno(), 'A', 'A');
        responder(oficial, fora.aluno(), 'A', 'A');
        em.flush();
        estudantes.aparecerNoRanking(bia.conta().contaId(), false);

        var liga = gamificacao.liga(ana.aluno().getId(), null);
        assertThat(liga.turma().id()).isEqualTo(turma);
        assertThat(liga.turmas()).extracting(LigaDaTurmaDTO.Turma::id).containsExactly(turma);
        assertThat(liga.ranking().linhas()).extracting(RankingDePontosDTO.Linha::nome).containsExactly("Ana", "Caio");
        assertThat(liga.ranking().linhas()).extracting(RankingDePontosDTO.Linha::pontos).containsExactly(18L, 0L);
        assertThat(liga.ranking().inicio().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);

        var propria = gamificacao.liga(bia.aluno().getId(), turma).ranking();
        assertThat(propria.linhas()).extracting(RankingDePontosDTO.Linha::nome).containsExactly("Bia", "Ana", "Caio");
        assertThat(propria.voce().posicao()).isEqualTo(1);

        assertThat(gamificacao.rankingDoMes(ana.aluno().getId()).linhas())
                .extracting(RankingDePontosDTO.Linha::studentId).doesNotContain(bia.aluno().getId());
        assertThat(gamificacao.rankingDoMes(bia.aluno().getId()).voce().pontos()).isEqualTo(25);

        assertThatThrownBy(() -> gamificacao.liga(ana.aluno().getId(), UUID.randomUUID()))
                .isInstanceOf(NaoEncontradoException.class);
        var semTurma = gamificacao.liga(fora.aluno().getId(), null);
        assertThat(semTurma.turmas()).isEmpty();
        assertThat(semTurma.ranking()).isNull();
        assertThatThrownBy(() -> gamificacao.liga(fora.aluno().getId(), turma)).isInstanceOf(NaoEncontradoException.class);
    }

    @Test
    void questaoDoDiaTemUmaTentativaPorDia() {
        Prova oficial = prova(1, true, false);
        db.update("update prova set segmento_id = ? where id = uuid_to_bin(?)", SegmentosDoBanco.PADRAO,
                oficial.getId().toString());
        var ana = aluno(1, "Ana");
        em.flush();
        em.clear();

        var hoje = questaoDoDia.hoje(ana.conta());
        assertThat(hoje.resposta()).isNull();
        assertThat(questaoDoDia.hoje(ana.conta()).questao().id()).isEqualTo(hoje.questao().id());

        var respondida = questaoDoDia.responder(ana.conta(), "a");
        assertThat(respondida.resposta().answer()).isEqualTo('A');
        assertThat(respondida.questao().id()).isEqualTo(hoje.questao().id());
        assertThatThrownBy(() -> questaoDoDia.responder(ana.conta(), "B")).isInstanceOf(ConflitoException.class);

        var depois = questaoDoDia.hoje(ana.conta());
        assertThat(depois.resposta().answer()).isEqualTo('A');
        assertThat(depois.resposta().answerCorrect()).isNotNull();
        assertThat(db.queryForObject("select count(*) from desempenho_questao where student_id = uuid_to_bin(?) "
                + "and fonte = 'QUIZ'", Integer.class, ana.aluno().getId().toString())).isOne();
        assertThatThrownBy(() -> questaoDoDia.hoje(docente())).isInstanceOf(AcessoNegadoException.class);
    }

    private record Perfil(ContaAutenticada conta, Student aluno) {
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

    private ContaAutenticada docente() {
        var u = new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.PROFESSOR);
        em.persist(u);
        return Contas.de(u);
    }

    private UUID convite(ContaAutenticada docente, UUID turma) {
        turmas.convite(docente, turma, LocalDate.now(clock).plusDays(1));
        return UUID.fromString(aplicacoes.detalhe(docente, turma).turma().convite());
    }

    private void responder(Prova prova, Student aluno, char... letras) {
        var questoes = prova.getQuestoes();
        tentativas.responder(prova.getId(), new ProvaResponderForm(java.util.stream.IntStream.range(0, letras.length)
                .mapToObj(i -> new ProvaRespostaForm(questoes.get(i).getId(), letras[i])).toList()), aluno.getId());
    }

    /** Repete a resposta da questão com outra fonte, acerto e dia, como se viesse de outra tentativa. */
    private void copiar(Student aluno, UUID questao, String fonte, boolean acertou, LocalDate dia) {
        db.update("""
                insert into desempenho_questao (id, student_id, prova_id, prova_questao_id, origem_id, topico,
                    disciplina, acertou, respondida, fonte, referencia_id, respondido_em, dia)
                select uuid_to_bin(uuid()), student_id, prova_id, prova_questao_id, origem_id, topico, disciplina, ?,
                    respondida, ?, uuid_to_bin(uuid()), ?, ?
                from desempenho_questao where student_id = uuid_to_bin(?) and prova_questao_id = uuid_to_bin(?) limit 1
                """, acertou, fonte, dia.atStartOfDay(), dia, aluno.getId().toString(), questao.toString());
    }

    /** Gabarito: todas A. Sem {@code oficial}, é uma prova criada por aluno. */
    private Prova prova(int questoes, boolean oficial, boolean modoProva) {
        var lista = java.util.stream.IntStream.range(0, questoes)
                .mapToObj(i -> new ProvaQuestaoForm("Q" + i, "a", "b", "c", "d", "e", 'A', null)).toList();
        var form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null, lista, null, null,
                modoProva ? LocalDate.now(clock).plusDays(2) : null, null, VisibilidadeProva.TODOS, null, null, modoProva);
        var prova = new Prova(form, UUID.randomUUID(), true);
        if (oficial) prova.tornarOficial();
        return provas.saveAndFlush(prova);
    }
}
