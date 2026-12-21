package com.dat.dateca.domain.caderno;

import com.dat.dateca.domain.desempenho.DesempenhoConsultaService;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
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
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Usa o MySQL do perfil dev; cada teste é desfeito no fim. Tópico com sufixo aleatório isola dos dados reais. */
@SpringBootTest
@Transactional
class CadernoIntegracaoTest {

    @Autowired CadernoService caderno;
    @Autowired CadernoItemRepository itens;
    @Autowired ProvaService provaService;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired DesempenhoQuestaoRepository desempenho;
    @Autowired DesempenhoConsultaService consulta;
    @Autowired EntityManager em;
    @Autowired com.dat.dateca.domain.prova.ProvaQuestaoRepository provaQuestoes;
    @Autowired org.springframework.transaction.support.TransactionTemplate transacao;
    @Autowired java.time.Clock clock;

    private final String disciplina = "Caderno " + UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);

    @Test
    void erroNaProvaEntraNoCadernoParaAmanhaEAcertoNaoEntra() {
        Student aluno = aluno(990000901L);
        Prova prova = prova(false, null);
        responder(prova, aluno, 'B', 'B');

        CadernoDTO lista = caderno.listar(aluno, null);
        assertThat(lista.ativos()).isEqualTo(1);
        assertThat(lista.paraHoje()).isZero();
        CadernoDTO.Topico topico = lista.topicos().getFirst();
        assertThat(topico.topico()).isEqualTo(disciplina);
        assertThat(topico.porCaixa()).containsExactly(1L, 0L, 0L, 0L);
        assertThat(topico.itens().getFirst().proximaRevisao()).isEqualTo(hoje.plusDays(1));
        assertThat(caderno.revisoesDeHoje(aluno).total()).isZero();

        UUID item = topico.itens().getFirst().id();
        assertThatThrownBy(() -> caderno.revisar(item, new RevisaoForm('A'), aluno))
                .isInstanceOf(CadernoConflitoException.class);
    }

    @Test
    void revisaoCertaSobeDeCaixaEErradaVoltaParaACaixaUm() {
        Student aluno = aluno(990000902L);
        Prova prova = prova(false, null);
        responder(prova, aluno, 'B', 'B');
        UUID item = vencerHoje(aluno);

        assertThat(caderno.resumo(aluno).revisoesHoje()).isEqualTo(1);
        RevisoesHojeDTO revisoes = caderno.revisoesDeHoje(aluno);
        assertThat(revisoes.itens()).singleElement().satisfies(r -> {
            assertThat(r.caixa()).isEqualTo(1);
            assertThat(r.origem()).isEqualTo("Prova " + disciplina);
        });

        RevisaoResultadoDTO certa = caderno.revisar(item, new RevisaoForm('A'), aluno);
        assertThat(certa.correta()).isTrue();
        assertThat(certa.caixa()).isEqualTo(2);
        assertThat(certa.proximaRevisao()).isEqualTo(hoje.plusDays(3));
        assertThat(certa.restantesHoje()).isZero();
        assertThatThrownBy(() -> caderno.revisar(item, new RevisaoForm('A'), aluno))
                .as("revisar duas vezes no mesmo dia").isInstanceOf(CadernoConflitoException.class);

        vencerHoje(aluno);
        RevisaoResultadoDTO errada = caderno.revisar(item, new RevisaoForm('C'), aluno);
        assertThat(errada.correta()).isFalse();
        assertThat(errada.correctAnswer()).isEqualTo('A');
        assertThat(errada.caixa()).isEqualTo(1);
        assertThat(errada.proximaRevisao()).isEqualTo(hoje.plusDays(1));
    }

    @Test
    void revisaoGravaDesempenhoQueNaoEntraNaEvolucao() {
        Student aluno = aluno(990000903L);
        Prova prova = prova(false, null);
        responder(prova, aluno, 'B', 'B');
        UUID item = vencerHoje(aluno);

        caderno.revisar(item, new RevisaoForm('A'), aluno);
        em.flush();

        assertThat(desempenho.findAll()).filteredOn(d -> d.getStudentId().equals(aluno.getId()))
                .extracting(d -> d.getFonte()).containsExactlyInAnyOrder(
                        FonteDesempenho.PROVA, FonteDesempenho.PROVA, FonteDesempenho.REVISAO);
        assertThat(consulta.evolucaoDoAluno(aluno, 4).totais().respondidas()).isEqualTo(2);
    }

    @Test
    void outroAlunoNaoRevisaNemVeOItem() {
        Student ana = aluno(990000904L);
        Student bia = aluno(990000905L);
        responder(prova(false, null), ana, 'B', 'B');
        UUID item = vencerHoje(ana);

        assertThatThrownBy(() -> caderno.revisar(item, new RevisaoForm('A'), bia))
                .isInstanceOf(EntityNotFoundException.class);
        assertThat(caderno.listar(bia, null).ativos()).isZero();
        assertThatThrownBy(() -> caderno.listar(null, null)).isInstanceOf(ProvaAccessDeniedException.class);
    }

    @Test
    void erroEmModoProvaSoApareceDepoisDoEncerramento() {
        Student aluno = aluno(990000906L);
        Prova prova = prova(true, hoje.plusDays(2));
        responder(prova, aluno, 'B', 'B');
        em.flush();

        assertThat(caderno.listar(aluno, null).ativos()).isZero();
        CadernoItem item = itens.findAll().stream().filter(i -> i.getStudentId().equals(aluno.getId()))
                .findFirst().orElseThrow();
        assertThat(item.getVisivelAPartir()).isEqualTo(hoje.plusDays(3));
        assertThat(item.getProximaRevisao()).isEqualTo(hoje.plusDays(3));
    }

    @Test
    void mesmaQuestaoErradaDeNovoNaoDuplicaOItem() {
        Student aluno = aluno(990000907L);
        Prova prova = prova(false, null);
        responder(prova, aluno, 'B', 'B');
        UUID questao = prova.getQuestoes().getFirst().getId();
        em.flush();

        caderno.registrarErro(desempenho.findAll().stream()
                .filter(d -> d.getStudentId().equals(aluno.getId()) && d.getProvaQuestaoId().equals(questao))
                .findFirst().orElseThrow(), null);
        em.flush();

        assertThat(itens.findAll()).filteredOn(i -> i.getStudentId().equals(aluno.getId()))
                .singleElement().satisfies(i -> assertThat(i.getErros()).isEqualTo(2));
    }

    @Test
    void backfillUsaARespostaMaisRecenteDeCadaQuestao() {
        Student aluno = aluno(990000908L);
        Prova prova = prova(false, null);
        responder(prova, aluno, 'B', 'B'); // erra a Q1
        Student outro = aluno(990000909L);
        responder(prova, outro, 'B', 'B');
        em.flush();
        // Simula o banco antes do caderno existir, e um acerto posterior do segundo aluno na Q1.
        em.createQuery("delete from CadernoItem c where c.studentId in :alunos")
                .setParameter("alunos", List.of(aluno.getId(), outro.getId())).executeUpdate();
        em.createQuery("update DesempenhoQuestao d set d.acertou = true, d.respondidoEm = :depois "
                        + "where d.studentId = :aluno and d.provaQuestaoId = :questao")
                .setParameter("depois", java.time.Instant.now().plusSeconds(60))
                .setParameter("aluno", outro.getId())
                .setParameter("questao", prova.getQuestoes().getFirst().getId()).executeUpdate();
        em.clear();

        // O backfill fica desligado nos testes (variável de ambiente); aqui ele é montado à mão.
        new CadernoBackfill(null, desempenho, itens, provaQuestoes, caderno, transacao, clock).preencher();
        em.flush();

        assertThat(itens.findAll()).filteredOn(i -> i.getStudentId().equals(aluno.getId())).hasSize(1);
        assertThat(itens.findAll()).filteredOn(i -> i.getStudentId().equals(outro.getId())).isEmpty();
    }

    /** Antecipa a revisão para hoje, como se os dias tivessem passado. */
    private UUID vencerHoje(Student aluno) {
        em.flush();
        em.createQuery("update CadernoItem c set c.proximaRevisao = :hoje where c.studentId = :aluno")
                .setParameter("hoje", hoje).setParameter("aluno", aluno.getId()).executeUpdate();
        em.clear();
        return itens.findAll().stream().filter(i -> i.getStudentId().equals(aluno.getId()))
                .findFirst().orElseThrow().getId();
    }

    private void responder(Prova prova, Student aluno, char primeira, char segunda) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(List.of(
                new ProvaRespostaForm(prova.getQuestoes().get(0).getId(), primeira),
                new ProvaRespostaForm(prova.getQuestoes().get(1).getId(), segunda))), aluno.getId());
    }

    /** Gabarito: A, B. Respondendo B, B, erra só a primeira. */
    private Prova prova(boolean modoProva, LocalDate encerramento) {
        var form = new ProvaForm("Prova " + disciplina, null, disciplina, PointsEnum.EASY, null, List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', "Comentário"),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", "e", 'B', null)),
                null, null, encerramento, null, VisibilidadeProva.TODOS, null, null, modoProva);
        return provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org")));
    }
}
