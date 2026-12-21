package com.dat.dateca.domain.friendship;

import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class FriendshipIntegracaoTest {
    private static final PageRequest PAGINA = PageRequest.of(0, 20);

    @Autowired FriendshipService amizades;
    @Autowired StudentRepository alunos;

    private Student ana;
    private Student bruno;
    private Student carla;

    @BeforeEach
    void preparar() {
        ana = aluno("Ana");
        bruno = aluno("Bruno");
        carla = aluno("Carla");
    }

    @Test
    void pedidoAceitoViraAmizadeParaOsDoisLados() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());
        assertThat(pedido.status()).isEqualTo(FriendshipStatus.PENDING);
        assertThat(amizades.listSent(ana.getId(), PAGINA).getContent()).extracting(FriendshipResponseDTO::id).containsExactly(pedido.id());
        assertThat(amizades.listReceived(bruno.getId(), PAGINA).getContent()).extracting(FriendshipResponseDTO::id).containsExactly(pedido.id());

        var aceito = amizades.accept(bruno.getId(), pedido.id());

        assertThat(aceito.status()).isEqualTo(FriendshipStatus.ACCEPTED);
        assertThat(amizades.countFriends(ana.getId())).isEqualTo(1);
        assertThat(amizades.countFriends(bruno.getId())).isEqualTo(1);
        assertThat(amizades.listFriends(ana.getId(), PAGINA).getContent()).extracting(FriendDTO::id).containsExactly(bruno.getId());
        assertThat(amizades.listReceived(bruno.getId(), PAGINA).getContent()).isEmpty();
    }

    @Test
    void soQuemRecebeuAceitaOuRecusaESoQuemEnviouCancela() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());

        assertThatThrownBy(() -> amizades.accept(ana.getId(), pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        assertThatThrownBy(() -> amizades.decline(ana.getId(), pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        assertThatThrownBy(() -> amizades.cancel(bruno.getId(), pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        // Quem não participa nem enxerga a amizade.
        assertThatThrownBy(() -> amizades.accept(carla.getId(), pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);

        assertThat(amizades.cancel(ana.getId(), pedido.id()).status()).isEqualTo(FriendshipStatus.CANCELLED);
    }

    @Test
    void naoDuplicaPedidoNemAmizadeEmNenhumaDirecao() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());

        assertThatThrownBy(() -> amizades.sendRequest(ana.getId(), bruno.getId())).isInstanceOf(DuplicateFriendshipException.class);
        assertThatThrownBy(() -> amizades.sendRequest(bruno.getId(), ana.getId())).isInstanceOf(DuplicateFriendshipException.class);

        amizades.accept(bruno.getId(), pedido.id());
        assertThatThrownBy(() -> amizades.sendRequest(bruno.getId(), ana.getId()))
                .isInstanceOf(DuplicateFriendshipException.class).hasMessageContaining("já são amigos");
    }

    @Test
    void depoisDeRecusadoOuRemovidoDaParaPedirDeNovoReaproveitandoORegistro() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());
        assertThat(amizades.decline(bruno.getId(), pedido.id()).status()).isEqualTo(FriendshipStatus.DECLINED);

        // Bruno agora pede: o registro é o mesmo, com a direção invertida.
        var novo = amizades.sendRequest(bruno.getId(), ana.getId());
        assertThat(novo.id()).isEqualTo(pedido.id());
        assertThat(novo.requesterId()).isEqualTo(bruno.getId());
        assertThat(novo.status()).isEqualTo(FriendshipStatus.PENDING);

        amizades.accept(ana.getId(), novo.id());
        amizades.remove(ana.getId(), novo.id());
        assertThat(amizades.countFriends(bruno.getId())).isZero();
        assertThat(amizades.sendRequest(ana.getId(), bruno.getId()).status()).isEqualTo(FriendshipStatus.PENDING);
    }

    @Test
    void bloqueioImpedeNovosPedidosESoQuemBloqueouDesbloqueia() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());
        amizades.block(bruno.getId(), pedido.id());

        assertThatThrownBy(() -> amizades.sendRequest(ana.getId(), bruno.getId())).isInstanceOf(BlockedUserException.class);
        assertThatThrownBy(() -> amizades.block(ana.getId(), pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        assertThatThrownBy(() -> amizades.unblock(ana.getId(), pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);

        amizades.unblock(bruno.getId(), pedido.id());
        assertThat(amizades.sendRequest(ana.getId(), bruno.getId()).status()).isEqualTo(FriendshipStatus.PENDING);
    }

    @Test
    void acoesForaDoStatusCertoSaoRecusadas() {
        var pedido = amizades.sendRequest(ana.getId(), bruno.getId());

        assertThatThrownBy(() -> amizades.remove(ana.getId(), pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        amizades.accept(bruno.getId(), pedido.id());
        assertThatThrownBy(() -> amizades.accept(bruno.getId(), pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        assertThatThrownBy(() -> amizades.cancel(ana.getId(), pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
    }

    @Test
    void pedidosInvalidos() {
        assertThatThrownBy(() -> amizades.sendRequest(ana.getId(), ana.getId())).isInstanceOf(CannotFriendYourselfException.class);
        assertThatThrownBy(() -> amizades.sendRequest(ana.getId(), UUID.randomUUID())).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> amizades.accept(ana.getId(), UUID.randomUUID())).isInstanceOf(FriendshipNotFoundException.class);
    }

    @Test
    void buscaMostraARelacaoComCadaAluno() {
        var nome = "Busca" + ThreadLocalRandom.current().nextInt(1_000_000);
        var amigo = aluno(nome + " Amigo");
        var pendente = aluno(nome + " Pendente");
        var estranho = aluno(nome + " Estranho");
        amizades.accept(amigo.getId(), amizades.sendRequest(ana.getId(), amigo.getId()).id());
        amizades.sendRequest(ana.getId(), pendente.getId());

        var resultado = amizades.searchUsers(ana.getId(), nome, PAGINA).getContent();

        assertThat(relacao(resultado, amigo)).isEqualTo(RelationshipStatus.FRIEND);
        assertThat(relacao(resultado, pendente)).isEqualTo(RelationshipStatus.PENDING_SENT);
        assertThat(relacao(resultado, estranho)).isEqualTo(RelationshipStatus.NONE);
        assertThat(relacao(amizades.searchUsers(pendente.getId(), nome + " Pendente", PAGINA).getContent(), pendente))
                .isEqualTo(RelationshipStatus.SELF);
    }

    private static RelationshipStatus relacao(java.util.List<UserSearchDTO> resultado, Student aluno) {
        return resultado.stream().filter(u -> u.id().equals(aluno.getId())).findFirst().orElseThrow().relationshipStatus();
    }

    private Student aluno(String nome) {
        long matricula = ThreadLocalRandom.current().nextLong(100_000_000L, 999_999_999L);
        return alunos.save(new Student(null, matricula, nome, null, null, 1, 0));
    }
}
