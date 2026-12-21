package com.dat.dateca.domain.gamificacao;

import com.dat.dateca.domain.desempenho.DesempenhoConsultaService;
import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.domain.prova.ProvaForm;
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
import com.dat.dateca.infra.config.ClockConfig;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Usa o MySQL do perfil dev; cada teste é desfeito no fim. Disciplina com sufixo aleatório isola dos dados reais. */
@SpringBootTest
@Transactional
class GamificacaoIntegracaoTest {

    @Autowired GamificacaoService gamificacao;
    @Autowired ConquistaAlunoRepository conquistas;
    @Autowired ProvaService provaService;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired FriendshipRepository amizades;
    @Autowired DesempenhoConsultaService consulta;
    @Autowired EntityManager em;

    private final String disciplina = "Gamificação " + UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);

    @Test
    void responderDesbloqueiaUmaVezSoEMantemADataDoPrimeiroDesbloqueio() {
        Student aluno = aluno(990001001L);
        responder(prova(5, false, null), aluno, 'A');
        em.flush();

        ConquistaAluno primeira = conquistas.findById(
                new ConquistaAluno.Chave(aluno.getId(), Conquista.PRIMEIRA_QUESTAO)).orElseThrow();
        Instant data = primeira.getDesbloqueadaEm();
        assertThat(conquistas.findByStudentId(aluno.getId())).extracting(ConquistaAluno::getCodigo)
                .contains(Conquista.PRIMEIRA_QUESTAO, Conquista.PRIMEIRA_PROVA, Conquista.PROVA_GABARITADA);

        responder(prova(5, false, null), aluno, 'A');
        assertThat(gamificacao.desbloquear(aluno.getId())).isEmpty();
        em.flush();
        em.clear();

        assertThat(conquistas.findByStudentId(aluno.getId()))
                .filteredOn(c -> c.getCodigo() == Conquista.PRIMEIRA_QUESTAO).singleElement()
                .satisfies(c -> assertThat(c.getDesbloqueadaEm()).isEqualTo(data));
    }

    @Test
    void modoProvaAbertoNaoDesbloqueiaGabaritoNemEntraNoRankingNemNaEvolucao() {
        Student aluno = aluno(990001002L);
        responder(prova(5, true, hoje.plusDays(2)), aluno, 'A');
        em.flush();

        assertThat(conquistas.findByStudentId(aluno.getId())).extracting(ConquistaAluno::getCodigo)
                .contains(Conquista.PRIMEIRA_QUESTAO).doesNotContain(Conquista.PROVA_GABARITADA);
        assertThat(gamificacao.rankingSemanal(aluno.getId()).linhas().getFirst().acertos()).isZero();
        assertThat(consulta.evolucaoDoAluno(aluno.getId(), 4).totais().respondidas()).isZero();
        assertThat(gamificacao.progresso(aluno.getId()).meta().feitas())
                .as("a meta conta questões respondidas, sem revelar acertos").isEqualTo(5);
    }

    @Test
    void sequenciaEMetaDaSemana() {
        Student aluno = aluno(990001003L);
        responder(prova(5, false, null), aluno, 'B');

        gamificacao.definirMeta(new MetaSemanalForm(5), aluno.getId());
        ProgressoDTO progresso = gamificacao.progresso(aluno.getId());

        assertThat(progresso.sequencia().atual()).isEqualTo(1);
        assertThat(progresso.sequencia().estudouHoje()).isTrue();
        assertThat(progresso.meta()).satisfies(m -> {
            assertThat(m.questoes()).isEqualTo(5);
            assertThat(m.definida()).isTrue();
            assertThat(m.feitas()).isEqualTo(5);
            assertThat(m.semanaInicio().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
            assertThat(m.semanaFim()).isEqualTo(m.semanaInicio().plusDays(6));
        });
        assertThat(gamificacao.conquistas(aluno.getId())).filteredOn(c -> c.codigo().equals("META_SEMANAL"))
                .singleElement().satisfies(c -> assertThat(c.desbloqueadaEm()).isNotNull());
    }

    @Test
    void rankingSemanalTemSoOAlunoEOsAmigosAceitos() {
        Student ana = aluno(990001004L);
        Student bia = aluno(990001005L);
        Student pendente = aluno(990001006L);
        Student estranho = aluno(990001007L);
        amizade(ana, bia, true);
        amizade(pendente, ana, false);
        Prova prova = prova(5, false, null);
        responder(prova, ana, 'A');
        responder(prova, bia, 'B');
        responder(prova, estranho, 'A');

        RankingSemanalDTO ranking = gamificacao.rankingSemanal(ana.getId());

        assertThat(ranking.linhas()).extracting(RankingSemanalDTO.Linha::studentId)
                .containsExactly(ana.getId(), bia.getId());
        assertThat(ranking.linhas().getFirst()).satisfies(l -> {
            assertThat(l.posicao()).isEqualTo(1);
            assertThat(l.acertos()).isEqualTo(5);
            assertThat(l.voce()).isTrue();
        });
        assertThat(ranking.linhas().get(1).acertos()).isZero();
        assertThatThrownBy(() -> gamificacao.rankingSemanal(null)).isInstanceOf(AcessoNegadoException.class);
    }

    private void amizade(Student de, Student para, boolean aceita) {
        Friendship amizade = new Friendship(de.getId(), para.getId());
        if (aceita) {
            amizade.accept();
        }
        amizades.save(amizade);
    }

    private void responder(Prova prova, Student aluno, char letra) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(prova.getQuestoes().stream()
                .map(q -> new ProvaRespostaForm(q.getId(), letra)).toList()), aluno.getId());
    }

    /** Gabarito: todas A. */
    private Prova prova(int questoes, boolean modoProva, LocalDate encerramento) {
        var lista = java.util.stream.IntStream.range(0, questoes)
                .mapToObj(i -> new ProvaQuestaoForm("Q" + i, "a", "b", "c", "d", "e", 'A', null)).toList();
        var form = new ProvaForm("Prova", null, disciplina, PointsEnum.EASY, null, lista, null, null, encerramento,
                null, VisibilidadeProva.TODOS, null, null, modoProva);
        return provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org")));
    }
}
