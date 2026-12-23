package com.dat.dateca.avisos;

import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sem {@code @Transactional}: confere que o listener roda depois do commit e grava numa transação própria. Grava no
 * MySQL do perfil dev e apaga tudo no fim.
 */
@SpringBootTest
class NotificacaoAposCommitTest {

    @Autowired ProvaService provaService;
    @Autowired JdbcTemplate db;
    @Autowired StudentRepository alunos;
    @Autowired FriendshipRepository amizades;
    @Autowired TransactionTemplate transacao;
    @Autowired EntityManager em;

    @Test
    void publicarProvaGeraOAvisoDepoisDoCommit() {
        long base = 991_000_000L + ThreadLocalRandom.current().nextInt(900_000) * 10L;
        Student autora = alunos.save(aluno(base + 1));
        Student amiga = alunos.save(aluno(base + 2));
        Friendship amizade = new Friendship(autora.getId(), amiga.getId());
        amizade.accept();
        amizades.save(amizade);
        UUID provaId = null;
        try {
            var questoes = List.of(new ProvaQuestaoForm("Q", "a", "b", null, null, null, 'A', null));
            var form = new ProvaForm("Aviso após commit", null, "Notificação", PointsEnum.EASY, null, questoes,
                    null, null, null, null, VisibilidadeProva.AMIGOS, null, null, false);
            provaService.criar(form, autora.getId());
            provaId = provaService.listarMinhas(autora.getId()).getFirst().id();

            assertThat(db.queryForList("select tipo, link, chave_dedup from notificacao where destinatario_id = uuid_to_bin(?)",
                    amiga.getId().toString())).singleElement().satisfies(n -> {
                        String link = (String) n.get("link");
                        assertThat(n.get("tipo")).isEqualTo("PROVA_PUBLICADA");
                        assertThat(n.get("chave_dedup")).isEqualTo("ABERTA:" + link.substring(link.lastIndexOf('/') + 1));
                    });
        } finally {
            UUID prova = provaId;
            transacao.executeWithoutResult(s -> {
                em.createNativeQuery("DELETE FROM notificacao WHERE destinatario_id IN (?1, ?2)")
                        .setParameter(1, autora.getId()).setParameter(2, amiga.getId()).executeUpdate();
                if (prova != null) {
                    provaService.excluir(prova, autora.getId());
                }
            });
            amizades.delete(amizade);
            alunos.deleteAll(List.of(autora, amiga));
        }
    }

    private static Student aluno(long matricula) {
        return new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1", matricula + "@example.org"));
    }
}
