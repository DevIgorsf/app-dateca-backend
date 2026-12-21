package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.avaliacoes.contracts.EntregasDeProva;
import com.dat.dateca.avaliacoes.contracts.QuestoesAplicadas;
import com.dat.dateca.domain.caderno.CadernoItem;
import com.dat.dateca.domain.caderno.CadernoItemRepository;
import com.dat.dateca.domain.caderno.CadernoService;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.DesempenhoService;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.questoes.contracts.PointsEnum;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Os backfills ficam desligados nos testes; aqui são montados à mão e desfeitos no fim com a transação. */
@SpringBootTest
@Transactional
class BackfillsIntegracaoTest {
    @Autowired EntregasDeProva entregas;
    @Autowired QuestoesAplicadas questoes;
    @Autowired DesempenhoService desempenhoService;
    @Autowired DesempenhoQuestaoRepository desempenho;
    @Autowired CadernoService caderno;
    @Autowired CadernoItemRepository itens;
    @Autowired TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired TransactionTemplate transacao;
    @Autowired EntityManager em;

    @Test
    void cadernoUsaARespostaMaisRecenteDeCadaQuestao() {
        UUID aluno = aluno(990000908L);
        UUID outro = aluno(990000909L);
        Prova prova = prova();
        errarAPrimeira(prova, aluno);
        errarAPrimeira(prova, outro);
        apagar("CadernoItem", aluno, outro);
        // Um acerto posterior do segundo aluno na primeira questão.
        em.createQuery("update DesempenhoQuestao d set d.acertou = true, d.respondidoEm = :depois "
                        + "where d.studentId = :aluno and d.provaQuestaoId = :questao")
                .setParameter("depois", Instant.now().plusSeconds(60)).setParameter("aluno", outro)
                .setParameter("questao", prova.getQuestoes().getFirst().getId()).executeUpdate();
        em.clear();

        new CadernoBackfill(null, desempenho, itens, questoes, caderno, transacao).preencher();
        em.flush();

        assertThat(caderno(aluno)).hasSize(1);
        assertThat(caderno(outro)).isEmpty();
    }

    @Test
    void desempenhoRecuperaEntregasAntigasSemRepetirAsRegistradas() {
        UUID aluno = aluno(990000910L);
        UUID outro = aluno(990000911L);
        Prova prova = prova();
        errarAPrimeira(prova, aluno);
        errarAPrimeira(prova, outro);
        apagar("DesempenhoQuestao", aluno);
        apagar("CadernoItem", aluno);
        em.clear();

        var backfill = new DesempenhoBackfill(null, entregas, desempenhoService, em);
        backfill.preencher();
        backfill.preencher();

        assertThat(linhas(aluno)).isEqualTo(2);
        assertThat(linhas(outro)).isEqualTo(2);
        assertThat(caderno(aluno)).singleElement().satisfies(i -> assertThat(i.getErros()).isOne());
        assertThat(caderno(outro)).singleElement().satisfies(i -> assertThat(i.getErros()).isOne());
    }

    @Test
    void cursorPercorreCadaEntregaUmaVez() {
        Prova prova = prova();
        for (long i = 0; i < 3; i++) errarAPrimeira(prova, aluno(990000912L + i));

        var lidas = new ArrayList<UUID>();
        List<UUID> pagina;
        while (!(pagina = entregas.depoisDe(lidas.isEmpty() ? null : lidas.getLast(), 2)).isEmpty()) lidas.addAll(pagina);

        assertThat(lidas).doesNotHaveDuplicates()
                .hasSize(em.createQuery("select count(s) from ProvaSubmissao s", Long.class).getSingleResult().intValue());
    }

    private List<CadernoItem> caderno(UUID aluno) {
        return em.createQuery("select c from CadernoItem c where c.studentId = :aluno", CadernoItem.class)
                .setParameter("aluno", aluno).getResultList();
    }

    private long linhas(UUID aluno) {
        return em.createQuery("select count(d) from DesempenhoQuestao d where d.studentId = :aluno", Long.class)
                .setParameter("aluno", aluno).getSingleResult();
    }

    private void apagar(String entidade, UUID... ids) {
        em.flush();
        em.createQuery("delete from " + entidade + " e where e.studentId in :alunos")
                .setParameter("alunos", List.of(ids)).executeUpdate();
    }

    private void errarAPrimeira(Prova prova, UUID aluno) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(prova.getQuestoes().stream()
                .map(q -> new ProvaRespostaForm(q.getId(), 'B')).toList()), aluno);
        em.flush();
    }

    /** Gabarito: A, B. */
    private Prova prova() {
        var form = new ProvaForm("Backfill", null, "Backfill", PointsEnum.EASY, null, List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", "e", 'B', null)),
                null, null, null, null, VisibilidadeProva.TODOS, null);
        return provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
    }

    private UUID aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org"))).getId();
    }
}
