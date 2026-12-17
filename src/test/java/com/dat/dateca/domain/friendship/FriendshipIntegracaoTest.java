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
        var pedido = amizades.sendRequest(ana, bruno.getId());
        assertThat(pedido.status()).isEqualTo(FriendshipStatus.PENDING);
        assertThat(amizades.listSent(ana, PAGINA).getContent()).extracting(FriendshipResponseDTO::id).containsExactly(pedido.id());
        assertThat(amizades.listReceived(bruno, PAGINA).getContent()).extracting(FriendshipResponseDTO::id).containsExactly(pedido.id());

        var aceito = amizades.accept(bruno, pedido.id());

        assertThat(aceito.status()).isEqualTo(FriendshipStatus.ACCEPTED);
        assertThat(amizades.countFriends(ana)).isEqualTo(1);
        assertThat(amizades.countFriends(bruno)).isEqualTo(1);
        assertThat(amizades.listFriends(ana, PAGINA).getContent()).extracting(FriendDTO::id).containsExactly(bruno.getId());
        assertThat(amizades.listReceived(bruno, PAGINA).getContent()).isEmpty();
    }

    @Test
    void soQuemRecebeuAceitaOuRecusaESoQuemEnviouCancela() {
        var pedido = amizades.sendRequest(ana, bruno.getId());

        assertThatThrownBy(() -> amizades.accept(ana, pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        assertThatThrownBy(() -> amizades.decline(ana, pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        assertThatThrownBy(() -> amizades.cancel(bruno, pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);
        // Quem não participa nem enxerga a amizade.
        assertThatThrownBy(() -> amizades.accept(carla, pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);

        assertThat(amizades.cancel(ana, pedido.id()).status()).isEqualTo(FriendshipStatus.CANCELLED);
    }

    @Test
    void naoDuplicaPedidoNemAmizadeEmNenhumaDirecao() {
        var pedido = amizades.sendRequest(ana, bruno.getId());

        assertThatThrownBy(() -> amizades.sendRequest(ana, bruno.getId())).isInstanceOf(DuplicateFriendshipException.class);
        assertThatThrownBy(() -> amizades.sendRequest(bruno, ana.getId())).isInstanceOf(DuplicateFriendshipException.class);

        amizades.accept(bruno, pedido.id());
        assertThatThrownBy(() -> amizades.sendRequest(bruno, ana.getId()))
                .isInstanceOf(DuplicateFriendshipException.class).hasMessageContaining("já são amigos");
    }

    @Test
    void depoisDeRecusadoOuRemovidoDaParaPedirDeNovoReaproveitandoORegistro() {
        var pedido = amizades.sendRequest(ana, bruno.getId());
        assertThat(amizades.decline(bruno, pedido.id()).status()).isEqualTo(FriendshipStatus.DECLINED);

        // Bruno agora pede: o registro é o mesmo, com a direção invertida.
        var novo = amizades.sendRequest(bruno, ana.getId());
        assertThat(novo.id()).isEqualTo(pedido.id());
        assertThat(novo.requesterId()).isEqualTo(bruno.getId());
        assertThat(novo.status()).isEqualTo(FriendshipStatus.PENDING);

        amizades.accept(ana, novo.id());
        amizades.remove(ana, novo.id());
        assertThat(amizades.countFriends(bruno)).isZero();
        assertThat(amizades.sendRequest(ana, bruno.getId()).status()).isEqualTo(FriendshipStatus.PENDING);
    }

    @Test
    void bloqueioImpedeNovosPedidosESoQuemBloqueouDesbloqueia() {
        var pedido = amizades.sendRequest(ana, bruno.getId());
        amizades.block(bruno, pedido.id());

        assertThatThrownBy(() -> amizades.sendRequest(ana, bruno.getId())).isInstanceOf(BlockedUserException.class);
        assertThatThrownBy(() -> amizades.block(ana, pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        assertThatThrownBy(() -> amizades.unblock(ana, pedido.id())).isInstanceOf(ForbiddenFriendshipActionException.class);

        amizades.unblock(bruno, pedido.id());
        assertThat(amizades.sendRequest(ana, bruno.getId()).status()).isEqualTo(FriendshipStatus.PENDING);
    }

    @Test
    void acoesForaDoStatusCertoSaoRecusadas() {
        var pedido = amizades.sendRequest(ana, bruno.getId());

        assertThatThrownBy(() -> amizades.remove(ana, pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        amizades.accept(bruno, pedido.id());
        assertThatThrownBy(() -> amizades.accept(bruno, pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
        assertThatThrownBy(() -> amizades.cancel(ana, pedido.id())).isInstanceOf(IllegalFriendshipStateException.class);
    }

    @Test
    void pedidosInvalidos() {
        assertThatThrownBy(() -> amizades.sendRequest(ana, ana.getId())).isInstanceOf(CannotFriendYourselfException.class);
        assertThatThrownBy(() -> amizades.sendRequest(ana, UUID.randomUUID())).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> amizades.accept(ana, UUID.randomUUID())).isInstanceOf(FriendshipNotFoundException.class);
    }

    @Test
    void buscaMostraARelacaoComCadaAluno() {
        var nome = "Busca" + ThreadLocalRandom.current().nextInt(1_000_000);
        var amigo = aluno(nome + " Amigo");
        var pendente = aluno(nome + " Pendente");
        var estranho = aluno(nome + " Estranho");
        amizades.accept(amigo, amizades.sendRequest(ana, amigo.getId()).id());
        amizades.sendRequest(ana, pendente.getId());

        var resultado = amizades.searchUsers(ana, nome, PAGINA).getContent();

        assertThat(relacao(resultado, amigo)).isEqualTo(RelationshipStatus.FRIEND);
        assertThat(relacao(resultado, pendente)).isEqualTo(RelationshipStatus.PENDING_SENT);
        assertThat(relacao(resultado, estranho)).isEqualTo(RelationshipStatus.NONE);
        assertThat(relacao(amizades.searchUsers(pendente, nome + " Pendente", PAGINA).getContent(), pendente))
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
