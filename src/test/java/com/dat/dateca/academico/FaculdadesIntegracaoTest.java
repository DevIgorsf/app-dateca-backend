package com.dat.dateca.academico;

import com.dat.dateca.Contas;
import com.dat.dateca.academico.application.CatalogoDeFaculdades;
import com.dat.dateca.academico.application.RegistroFaculdades.Dados;
import com.dat.dateca.academico.application.RegistroFaculdades.Situacao;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentService;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.gamificacao.application.PlacarDasFaculdades;
import com.dat.dateca.gamificacao.application.PlacarDasFaculdades.Periodo;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Catálogo de faculdades, escolha e sugestão do aluno e placar faculdade contra faculdade. Desfeito no fim. */
@SpringBootTest
@Transactional
class FaculdadesIntegracaoTest {

    @Autowired CatalogoDeFaculdades catalogo;
    @Autowired PlacarDasFaculdades placar;
    @Autowired StudentService estudantes;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    private final long base = ThreadLocalRandom.current().nextLong(100_000_000L, 800_000_000L);
    private final String marca = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void alunoEscolheDoCatalogoOuSugereEAAdministracaoAprovaJuntaOuRecusa() {
        var federal = catalogo.criar(new Dados("  Universidade   Federal " + marca + " ", "UF" + marca, "Recife", "pe"));
        assertThat(federal.nome()).isEqualTo("Universidade Federal " + marca);
        assertThat(federal.uf()).isEqualTo("PE");
        assertThat(federal.situacao()).isEqualTo(Situacao.ATIVA);
        assertThatThrownBy(() -> catalogo.criar(new Dados("universidade federal " + marca, null, null, null)))
                .isInstanceOf(ConflitoException.class);
        assertThatThrownBy(() -> catalogo.criar(new Dados("Faculdade " + marca, null, null, "XX")))
                .isInstanceOf(RequisicaoInvalidaException.class);
        assertThat(catalogo.buscar("uf" + marca)).extracting(CatalogoDeFaculdades.Opcao::id).containsExactly(federal.id());

        var ana = aluno(1, "Ana");
        var bia = aluno(2, "Bia");
        assertThat(catalogo.minha(ana).faculdade()).isNull();
        assertThat(catalogo.escolher(ana, federal.id()).faculdade().aprovada()).isTrue();

        var sugerida = catalogo.sugerir(bia, new Dados("Faculdade Nova " + marca, null, "Natal", "RN")).faculdade();
        assertThat(sugerida.aprovada()).isFalse();
        assertThat(catalogo.buscar("Nova " + marca)).isEmpty();
        assertThatThrownBy(() -> catalogo.escolher(ana, sugerida.id())).isInstanceOf(NaoEncontradoException.class);
        // A mesma sugestão com outra caixa vai para a faculdade já sugerida.
        assertThat(catalogo.sugerir(ana, new Dados("FACULDADE NOVA " + marca, null, null, null)).faculdade().id())
                .isEqualTo(sugerida.id());
        assertThat(catalogo.listar(Situacao.SUGERIDA)).filteredOn(i -> i.id() == sugerida.id())
                .extracting(CatalogoDeFaculdades.Item::alunos).containsExactly(2L);

        // A sugestão que fica sem ninguém some da fila.
        catalogo.escolher(ana, federal.id());
        catalogo.sair(bia);
        assertThat(catalogo.listar(null)).extracting(CatalogoDeFaculdades.Item::id).doesNotContain(sugerida.id());

        var caio = aluno(3, "Caio");
        long duplicada = catalogo.sugerir(caio, new Dados("Federal " + marca, null, null, null)).faculdade().id();
        assertThatThrownBy(() -> catalogo.juntar(duplicada, duplicada)).isInstanceOf(RequisicaoInvalidaException.class);
        assertThat(catalogo.juntar(duplicada, federal.id()).alunos()).isEqualTo(2);
        assertThat(catalogo.minha(caio).faculdade().id()).isEqualTo(federal.id());

        var davi = aluno(4, "Davi");
        long nova = catalogo.sugerir(davi, new Dados("fac medicina " + marca, null, null, null)).faculdade().id();
        assertThatThrownBy(() -> catalogo.juntar(federal.id(), nova)).isInstanceOf(ConflitoException.class);
        assertThatThrownBy(() -> catalogo.aprovar(nova, new Dados("Universidade Federal " + marca, null, null, null)))
                .isInstanceOf(ConflitoException.class);
        var aprovada = catalogo.aprovar(nova, new Dados("Faculdade de Medicina " + marca, "FM" + marca, "Natal", "RN"));
        assertThat(aprovada.situacao()).isEqualTo(Situacao.ATIVA);
        assertThat(catalogo.minha(davi).faculdade().aprovada()).isTrue();
        assertThatThrownBy(() -> catalogo.aprovar(nova, new Dados("Outra " + marca, null, null, null)))
                .isInstanceOf(ConflitoException.class);

        assertThatThrownBy(() -> catalogo.excluir(federal.id())).isInstanceOf(ConflitoException.class);
        var eva = aluno(5, "Eva");
        long recusada = catalogo.sugerir(eva, new Dados("Teste " + marca, null, null, null)).faculdade().id();
        catalogo.excluir(recusada);
        assertThat(catalogo.minha(eva).faculdade()).isNull();
        assertThatThrownBy(() -> catalogo.excluir(recusada)).isInstanceOf(NaoEncontradoException.class);
        assertThatThrownBy(() -> catalogo.minha(docente())).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    void placarOrdenaPorPontosPorAlunoComMinimoDeAlunos() {
        long a = catalogo.criar(new Dados("A " + marca, null, null, null)).id();
        long b = catalogo.criar(new Dados("B " + marca, null, null, null)).id();
        long c = catalogo.criar(new Dados("C " + marca, null, null, null)).id();
        var ana = aluno(1, "Ana");
        var alunosDeA = List.of(ana, aluno(2, "A2"), aluno(3, "A3"));
        var bia = aluno(4, "Bia");
        var alunosDeB = List.of(bia, aluno(5, "B2"), aluno(6, "B3"));
        var caio = aluno(7, "Caio");
        var alunosDeC = List.of(caio, aluno(8, "C2"));
        alunosDeA.forEach(x -> catalogo.escolher(x, a));
        alunosDeB.forEach(x -> catalogo.escolher(x, b));
        alunosDeC.forEach(x -> catalogo.escolher(x, c));
        var sugeriu = aluno(9, "Sugeriu");
        catalogo.sugerir(sugeriu, new Dados("Sugerida " + marca, null, null, null));
        var semFaculdade = aluno(10, "Sem");

        Prova oficial = prova(2);
        responder(oficial, ana, 'A', 'A');
        responder(oficial, bia, 'A', 'B');
        responder(oficial, alunosDeB.get(1), 'A', 'B');
        responder(oficial, caio, 'A', 'A');
        em.flush();
        // Quem saiu dos rankings continua somando para a faculdade.
        estudantes.aparecerNoRanking(bia.contaId(), false);

        var semana = placar.doAluno(ana, Periodo.SEMANA);
        var minhas = semana.linhas().stream().filter(l -> Set.of(a, b, c).contains(l.faculdade())).toList();
        // B: 2 × (10 + 3 + 5) = 36 pontos por 3 alunos. A: 10 + 10 + 5 = 25 por 3. C tem só 2 alunos.
        assertThat(minhas).extracting(PlacarDasFaculdades.Linha::faculdade).containsExactly(b, a);
        assertThat(minhas.getFirst().pontos()).isEqualTo(36);
        assertThat(minhas.getFirst().pontosPorAluno()).isEqualTo(12.0);
        assertThat(minhas.getFirst().ativos()).isEqualTo(2);
        assertThat(minhas.get(1).pontosPorAluno()).isEqualTo(8.3);
        assertThat(minhas.get(1).sua()).isTrue();
        assertThat(semana.sua().linha().faculdade()).isEqualTo(a);
        assertThat(semana.inicio().getDayOfWeek()).isEqualTo(java.time.DayOfWeek.MONDAY);
        assertThat(semana.minimo()).isEqualTo(PlacarDasFaculdades.MINIMO);

        var daC = placar.doAluno(caio, Periodo.SEMANA).sua();
        assertThat(daC.aprovada()).isTrue();
        assertThat(daC.linha()).isNull();
        assertThat(daC.faltam()).isEqualTo(1);
        var daSugerida = placar.doAluno(sugeriu, Periodo.SEMANA).sua();
        assertThat(daSugerida.aprovada()).isFalse();
        assertThat(daSugerida.linha()).isNull();
        assertThat(placar.doAluno(semFaculdade, Periodo.SEMANA).sua()).isNull();

        var mes = placar.doAluno(ana, Periodo.MES);
        assertThat(mes.inicio()).isEqualTo(LocalDate.now(clock).withDayOfMonth(1));
        assertThat(mes.sua().linha().pontos()).isEqualTo(25);
        assertThatThrownBy(() -> placar.doAluno(docente(), Periodo.SEMANA)).isInstanceOf(AcessoNegadoException.class);
    }

    private ContaAutenticada aluno(int ordem, String nome) {
        long login = base + ordem;
        var u = new User(null, String.valueOf(login), "teste", RoleEnum.STUDENT);
        em.persist(u);
        var s = new Student(null, login, nome, null, null, 1, 0);
        s.vincular(u.getId());
        em.persist(s);
        em.flush();
        return Contas.de(u);
    }

    private ContaAutenticada docente() {
        var u = new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.PROFESSOR);
        em.persist(u);
        return Contas.de(u);
    }

    private void responder(Prova prova, ContaAutenticada conta, char... letras) {
        UUID aluno = em.createQuery("select s.id from Student s where s.usuarioId = :u", UUID.class)
                .setParameter("u", conta.contaId()).getSingleResult();
        var questoes = prova.getQuestoes();
        tentativas.responder(prova.getId(), new ProvaResponderForm(IntStream.range(0, letras.length)
                .mapToObj(i -> new ProvaRespostaForm(questoes.get(i).getId(), letras[i])).toList()), aluno);
    }

    /** Prova oficial com gabarito A em todas. */
    private Prova prova(int questoes) {
        var lista = IntStream.range(0, questoes)
                .mapToObj(i -> new ProvaQuestaoForm("Q" + i, "a", "b", "c", "d", "e", 'A', null)).toList();
        var form = new ProvaForm("Prova", null, "Faculdades " + marca, PointsEnum.EASY, null, lista, null, null,
                null, null, VisibilidadeProva.TODOS, null, null, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        return provas.saveAndFlush(prova);
    }
}
