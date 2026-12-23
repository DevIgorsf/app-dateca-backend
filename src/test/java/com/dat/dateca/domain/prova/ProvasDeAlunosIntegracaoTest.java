package com.dat.dateca.domain.prova;

import com.dat.dateca.avaliacoes.application.DenunciasDeProvas;
import com.dat.dateca.avaliacoes.application.TentativasProva;
import com.dat.dateca.domain.simulado.BancoParaProvaDTO;
import com.dat.dateca.domain.simulado.FiltroSimulado;
import com.dat.dateca.domain.simulado.SimuladoService;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.questoes.contracts.PointsEnum;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Provas entre colegas e desafios públicos montados com o banco oficial. Cada teste é desfeito no fim. */
@SpringBootTest
@Transactional
class ProvasDeAlunosIntegracaoTest {
    @Autowired ProvaService provaService;
    @Autowired TentativasProva tentativas;
    @Autowired SimuladoService simulados;
    @Autowired DenunciasDeProvas denuncias;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired EntityManager em;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    private final String disciplina = "Desafio " + UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
    private final ContaAutenticada admin = new ContaAutenticada(1, Papel.ADMIN);
    private Student autora;
    private Student ana;
    private Student bruno;
    private Prova oficial;

    @BeforeEach
    void preparar() {
        long base = 990001000L + (System.nanoTime() % 1000) * 3;
        autora = aluno(base);
        ana = aluno(base + 1);
        bruno = aluno(base + 2);
        oficial = oficial("Banco " + disciplina, hoje.minusDays(1), null, "Infarto agudo", "Asma grave");
    }

    @Test
    void doisAlunosFazemOMesmoDesafioEmCondicoesIguaisSemMudarORankingGeral() {
        var banco = banco(autora, "");
        assertThat(banco.total()).isEqualTo(2);
        assertThat(banco.itens()).allSatisfy(q -> assertThat(q.alternativas()).hasSize(5));

        var criada = provaService.criar(desafio(banco.itens().stream().map(BancoParaProvaDTO.Item::id).toList()), autora.getId());
        assertThat(criada.questoes()).allSatisfy(q -> {
            assertThat(q.bancoId()).isNotNull();
            assertThat(q.correctAnswer()).as("a autora não vê o gabarito do banco").isNull();
        });
        assertThatThrownBy(() -> tentativas.iniciar(criada.id(), autora.getId())).isInstanceOf(ProvaConflitoException.class);
        int pontosAntes = pontos(ana) + pontos(bruno) + pontos(autora);

        var daAna = tentativas.iniciar(criada.id(), ana.getId());
        var doBruno = tentativas.iniciar(criada.id(), bruno.getId());
        assertThat(daAna.questoes()).extracting(ProvaQuestaoAlunoDTO::id)
                .containsExactlyElementsOf(doBruno.questoes().stream().map(ProvaQuestaoAlunoDTO::id).toList());
        assertThat(daAna.questoes()).extracting(ProvaQuestaoAlunoDTO::statement)
                .containsExactlyInAnyOrder("Infarto agudo", "Asma grave");
        assertThat(Duration.between(daAna.tentativa().iniciadoEm(), daAna.tentativa().prazo()))
                .isEqualTo(Duration.between(doBruno.tentativa().iniciadoEm(), doBruno.tentativa().prazo()))
                .isEqualTo(Duration.ofMinutes(30));

        var resultado = responder(criada.id(), daAna, 'A', ana);
        responder(criada.id(), doBruno, 'B', bruno);
        assertThat(resultado.gabaritoDisponivel()).isFalse();
        assertThatThrownBy(() -> responder(criada.id(), daAna, 'A', ana)).isInstanceOf(ProvaConflitoException.class);
        assertThatThrownBy(() -> provaService.ranking(criada.id(), ana.getId())).isInstanceOf(ProvaConflitoException.class);

        em.flush();
        em.clear();
        assertThat(pontos(ana) + pontos(bruno) + pontos(autora)).as("o ranking geral não muda").isEqualTo(pontosAntes);
        encerrar(criada.id());
        assertThat(provaService.ranking(criada.id(), bruno.getId())).extracting(ProvaRankingDTO::studentId)
                .containsExactly(ana.getId(), bruno.getId());
    }

    @Test
    void desafioPublicoUsaSoOBancoComTempoModoProvaEEncerramento() {
        var doBanco = banco(autora, "").itens().getFirst().id();
        var digitada = new ProvaQuestaoForm("Digitada", "a", "b", "c", "d", "e", 'A', null);
        var noBanco = new ProvaQuestaoForm(null, null, null, null, null, null, null, null, doBanco);

        assertThatThrownBy(() -> provaService.criar(form(List.of(noBanco, digitada), VisibilidadeProva.TODOS, 30, true),
                autora.getId())).isInstanceOf(ProvaInvalidaException.class).hasMessageContaining("só questões do banco");
        assertThatThrownBy(() -> provaService.criar(form(List.of(noBanco), VisibilidadeProva.TODOS, null, true),
                autora.getId())).isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> provaService.criar(form(List.of(noBanco), VisibilidadeProva.TODOS, 30, false),
                autora.getId())).isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> provaService.criar(form(List.of(digitada), VisibilidadeProva.GRUPO, null, false),
                autora.getId())).isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> provaService.criar(form(List.of(noBanco, noBanco), VisibilidadeProva.AMIGOS, null, false),
                autora.getId())).isInstanceOf(ProvaInvalidaException.class).hasMessageContaining("já está");

        var entreColegas = provaService.criar(form(List.of(digitada, noBanco), VisibilidadeProva.AMIGOS, null, false),
                autora.getId());
        assertThat(entreColegas.questoes()).extracting(ProvaQuestaoDTO::correctAnswer).containsExactly('A', null);
        var copia = provas.findById(entreColegas.id()).orElseThrow().getQuestoes().get(1);
        assertThat(copia.getStatement()).isIn("Infarto agudo", "Asma grave");
        assertThat(copia.getCorrectAnswer()).isEqualTo('A');
    }

    @Test
    void questaoDeProvaEmAplicacaoNaoEntraNaMontagem() {
        var emAplicacao = oficial("Em aplicação " + disciplina, hoje.plusDays(3), 40, "Sepse neonatal");
        var protegida = emAplicacao.getQuestoes().getFirst().getId();

        assertThat(banco(autora, "").itens()).extracting(BancoParaProvaDTO.Item::id).doesNotContain(protegida);
        assertThat(banco(autora, "infarto").itens()).extracting(BancoParaProvaDTO.Item::enunciado)
                .containsExactly("Infarto agudo");
        assertThatThrownBy(() -> provaService.criar(form(List.of(new ProvaQuestaoForm(null, null, null, null, null,
                null, null, null, protegida)), VisibilidadeProva.AMIGOS, null, false), autora.getId()))
                .isInstanceOf(ProvaInvalidaException.class).hasMessageContaining("não está mais disponível");
    }

    @Test
    void denunciaLevaARetiradaPeloPainelEADevolucao() {
        var desafio = provaService.criar(desafio(banco(autora, "").itens().stream().map(BancoParaProvaDTO.Item::id).toList()),
                autora.getId()).id();
        var pedido = new DenunciasDeProvas.Pedido(DenunciasDeProvas.Motivo.OFENSIVO, "  Texto ofensivo na descrição ");

        assertThatThrownBy(() -> denuncias.denunciar(desafio, pedido, autora.getId())).isInstanceOf(ProvaConflitoException.class);
        assertThatThrownBy(() -> denuncias.denunciar(desafio, new DenunciasDeProvas.Pedido(DenunciasDeProvas.Motivo.OUTRO, " "),
                ana.getId())).isInstanceOf(ProvaInvalidaException.class);
        assertThatThrownBy(() -> denuncias.denunciar(oficial.getId(), pedido, ana.getId())).isInstanceOf(ProvaConflitoException.class);
        var administrador = new com.dat.dateca.domain.user.User(null, "adm-" + UUID.randomUUID(), "x",
                com.dat.dateca.domain.user.RoleEnum.ADMIN);
        em.persist(administrador);
        em.flush();
        denuncias.denunciar(desafio, pedido, ana.getId());
        assertThat(db.queryForList("select mensagem from notificacao where conta_id = ? and tipo = 'DENUNCIA_DE_PROVA'",
                String.class, administrador.getId())).as("a administração é avisada").hasSize(1);
        assertThatThrownBy(() -> denuncias.denunciar(desafio, pedido, ana.getId())).isInstanceOf(ProvaConflitoException.class);

        var fila = denunciada(desafio);
        assertThat(fila.pendentes()).isEqualTo(1);
        assertThat(fila.desafio()).isTrue();
        assertThat(fila.denuncias().getFirst().detalhe()).isEqualTo("Texto ofensivo na descrição");

        tentativas.iniciar(desafio, bruno.getId());
        denuncias.retirar(desafio, new DenunciasDeProvas.Retirada("Conteúdo ofensivo"), admin);
        em.flush();
        em.clear();
        assertThat(denunciada(desafio).pendentes()).isZero();
        assertThat(provaService.listarPublicas(ana.getId())).extracting(ProvaResumoDTO::id).doesNotContain(desafio);
        assertThatThrownBy(() -> tentativas.iniciar(desafio, bruno.getId())).isInstanceOf(ProvaAccessDeniedException.class);
        var vista = provaService.buscarDetalhe(desafio, autora.getId());
        assertThat(vista.status()).isEqualTo("Retirada");
        assertThat(vista.retiradaMotivo()).isEqualTo("Conteúdo ofensivo");
        assertThatThrownBy(() -> denuncias.arquivar(desafio, admin)).isInstanceOf(ProvaConflitoException.class);

        denuncias.restaurar(desafio);
        em.flush();
        em.clear();
        assertThat(provaService.listarPublicas(ana.getId())).extracting(ProvaResumoDTO::id).contains(desafio);
    }

    private DenunciasDeProvas.ProvaDenunciada denunciada(UUID prova) {
        return denuncias.listar().provas().stream().filter(p -> p.id().equals(prova)).findFirst().orElseThrow();
    }

    private ProvaResultadoDTO responder(UUID prova, ProvaAlunoDTO aberta, char letra, Student aluno) {
        return tentativas.responder(prova, new ProvaResponderForm(aberta.questoes().stream()
                .map(q -> new ProvaRespostaForm(q.id(), letra)).toList()), aluno.getId());
    }

    private void encerrar(UUID prova) {
        em.createQuery("update Prova p set p.dataEncerramento = :ontem where p.id = :id")
                .setParameter("ontem", hoje.minusDays(1)).setParameter("id", prova).executeUpdate();
        em.clear();
    }

    private BancoParaProvaDTO banco(Student aluno, String texto) {
        em.flush();
        return simulados.bancoParaProva(aluno.getId(), new FiltroSimulado(disciplina, null, null, null, null, null), texto, 0);
    }

    private ProvaForm desafio(List<UUID> questoes) {
        return form(questoes.stream().map(id -> new ProvaQuestaoForm(null, null, null, null, null, null, null, null, id))
                .toList(), VisibilidadeProva.TODOS, 30, true);
    }

    private ProvaForm form(List<ProvaQuestaoForm> questoes, VisibilidadeProva visibilidade, Integer minutos, boolean modoProva) {
        return new ProvaForm("Desafio da semana", null, disciplina, PointsEnum.HARD, null, questoes, null, null,
                hoje.plusDays(3), null, visibilidade, null, minutos, modoProva);
    }

    private Prova oficial(String titulo, LocalDate encerramento, Integer minutos, String... enunciados) {
        var form = new ProvaForm(titulo, null, disciplina, PointsEnum.EASY, null,
                java.util.Arrays.stream(enunciados).map(e -> new ProvaQuestaoForm(e, "a", "b", "c", "d", "e", 'A', null)).toList(),
                hoje.minusDays(10), null, encerramento, null, VisibilidadeProva.TODOS, null, minutos, false);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        return provas.saveAndFlush(prova);
    }

    private int pontos(Student aluno) {
        return alunos.findById(aluno.getId()).orElseThrow().getPoints();
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1", matricula + "@example.org")));
    }
}
