package com.dat.dateca.domain.ranking;

import com.dat.dateca.domain.friendship.FriendshipService;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.student.StudentService;
import com.dat.dateca.domain.student.StudentWithIndex;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class RankingIntegracaoTest {
    // Pontos bem acima de qualquer aluno real, para os alunos do teste ocuparem o topo do ranking geral.
    private static final int BASE = 1_000_000_000;

    @Autowired RankingService ranking;
    @Autowired StudentService estudantes;
    @Autowired FriendshipService amizades;
    @Autowired StudentRepository alunos;
    @Autowired com.dat.dateca.domain.user.UserRepository usuarios;

    private final long matriculaBase = ThreadLocalRandom.current().nextLong(100_000_000L, 900_000_000L);

    @Test
    void rankingDeAmigosIncluiSoAmigosAceitosEOProprioAluno() {
        var ana = aluno(1, "Ana", 50);
        var bruno = aluno(2, "Bruno", 80);
        var carla = aluno(3, "Carla", 100);
        var dani = aluno(4, "Dani", 50);
        amizade(ana, bruno);
        amizade(dani, ana);
        amizades.sendRequest(ana.getId(), carla.getId()); // pendente: não entra

        var resposta = ranking.getFriendsRanking(ana.getId(), PageRequest.of(0, 20));

        assertThat(resposta.content().getContent()).extracting(RankingItemDTO::name).containsExactly("Bruno", "Ana", "Dani");
        assertThat(resposta.content().getContent()).extracting(RankingItemDTO::position).containsExactly(1, 2, 3);
        // Empate em pontos: vem antes quem tem a menor matrícula (Ana).
        assertThat(resposta.currentUser().position()).isEqualTo(2);
        assertThat(resposta.currentUser().xp()).isEqualTo(50);
    }

    @Test
    void posicaoContinuaNaSegundaPagina() {
        var ana = aluno(1, "Ana", 10);
        amizade(ana, aluno(2, "Bruno", 30));
        amizade(ana, aluno(3, "Carla", 20));

        var segunda = ranking.getFriendsRanking(ana.getId(), PageRequest.of(1, 2));

        assertThat(segunda.content().getTotalElements()).isEqualTo(3);
        assertThat(segunda.content().getContent()).extracting(RankingItemDTO::position).containsExactly(3);
        assertThat(segunda.currentUser().position()).isEqualTo(3);
    }

    @Test
    void semAmigosOAlunoEPrimeiroDeSiMesmo() {
        var ana = aluno(1, "Ana", 0);

        var resposta = ranking.getFriendsRanking(ana.getId(), PageRequest.of(0, 20));

        assertThat(resposta.content().getContent()).extracting(RankingItemDTO::name).containsExactly("Ana");
        assertThat(resposta.currentUser().position()).isEqualTo(1);
    }

    @Test
    void rankingGeralOrdenaPorPontosComPosicaoAPartirDeUm() {
        aluno(1, "Terceiro", BASE + 10);
        aluno(2, "Primeiro", BASE + 30);
        aluno(3, "Segundo", BASE + 20);

        List<StudentWithIndex> geral = estudantes.rankingAll(null);

        assertThat(geral.subList(0, 3)).extracting(s -> s.student().name()).containsExactly("Primeiro", "Segundo", "Terceiro");
        assertThat(geral.subList(0, 3)).extracting(StudentWithIndex::index).containsExactly(1, 2, 3);
        assertThat(geral.subList(0, 3)).noneMatch(s -> s.student().voce());
    }

    @Test
    void quemSaiDoRankingSomeParaOsOutrosMasSeVe() {
        var primeiro = aluno(1, "Primeiro", BASE + 30);
        var oculto = aluno(2, "Oculto", BASE + 20);
        var terceiro = aluno(3, "Terceiro", BASE + 10);
        amizade(primeiro, oculto);
        amizade(terceiro, oculto);
        estudantes.aparecerNoRanking(oculto.getUsuarioId(), false);

        assertThat(estudantes.rankingAll(primeiro.getUsuarioId()).subList(0, 2))
                .extracting(s -> s.student().name()).containsExactly("Primeiro", "Terceiro");
        List<StudentWithIndex> visto = estudantes.rankingAll(oculto.getUsuarioId());
        assertThat(visto.subList(0, 3)).extracting(s -> s.student().name())
                .containsExactly("Primeiro", "Oculto", "Terceiro");
        assertThat(visto.get(1).student().voce()).isTrue();
        assertThat(visto.get(1).index()).isEqualTo(2);

        assertThat(ranking.getFriendsRanking(primeiro.getId(), PageRequest.of(0, 20)).content().getContent())
                .extracting(RankingItemDTO::name).containsExactly("Primeiro");
        var proprio = ranking.getFriendsRanking(oculto.getId(), PageRequest.of(0, 20));
        assertThat(proprio.content().getContent()).extracting(RankingItemDTO::name)
                .containsExactly("Primeiro", "Oculto", "Terceiro");

        estudantes.aparecerNoRanking(oculto.getUsuarioId(), true);
        assertThat(estudantes.rankingAll(primeiro.getUsuarioId()).subList(0, 3))
                .extracting(s -> s.student().name()).containsExactly("Primeiro", "Oculto", "Terceiro");
    }

    @Test
    void rankingDoAlunoMostraDoisAcimaEDoisAbaixoComAMesmaNumeracaoDoGeral() {
        long quarto = 0;
        for (int i = 1; i <= 6; i++) {
            var criado = aluno(i, "Aluno " + i, BASE + 100 - i);
            if (i == 4) quarto = criado.getUsuarioId();
        }

        List<StudentWithIndex> vizinhanca = estudantes.rankingStudent(quarto);

        assertThat(vizinhanca).extracting(s -> s.student().name())
                .containsExactly("Aluno 2", "Aluno 3", "Aluno 4", "Aluno 5", "Aluno 6");
        assertThat(vizinhanca).extracting(StudentWithIndex::index).containsExactly(2, 3, 4, 5, 6);
        assertThat(estudantes.rankingStudent(-1L)).isNull();
    }

    private Student aluno(int ordem, String nome, int pontos) {
        var aluno = new Student(null, matriculaBase + ordem, nome, null, null, 1, pontos);
        aluno.vincular(usuarios.save(new com.dat.dateca.domain.user.User(null, String.valueOf(matriculaBase + ordem),
                "teste", com.dat.dateca.domain.user.RoleEnum.STUDENT)).getId());
        return alunos.save(aluno);
    }

    private void amizade(Student quemPede, Student quemAceita) {
        amizades.accept(quemAceita.getId(), amizades.sendRequest(quemPede.getId(), quemAceita.getId()).id());
    }
}
