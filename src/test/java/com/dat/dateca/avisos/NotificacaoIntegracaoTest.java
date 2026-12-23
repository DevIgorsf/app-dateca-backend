package com.dat.dateca.avisos;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.aprendizado.contracts.DesempenhoRegistrado;
import com.dat.dateca.avaliacoes.application.AvisosDeProva;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.friendship.Friendship;
import com.dat.dateca.domain.gamificacao.SuperacaoSemanal;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.avisos.application.CaixaDeAvisos;
import com.dat.dateca.avisos.application.Destinatarios;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.Notificacao;
import org.springframework.jdbc.core.JdbcTemplate;
import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.prova.Prova;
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

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Usa o MySQL do perfil dev; cada teste é desfeito no fim. Os avisos são chamados direto no serviço que decide cada um:
 * dentro da transação do teste o listener ({@code AFTER_COMMIT}) nunca roda.
 */
@SpringBootTest
@Transactional
class NotificacaoIntegracaoTest {

    @Autowired AvisosDeProva avisos;
    @Autowired SuperacaoSemanal superacao;
    @Autowired CaixaDeAvisos notificacoes;
    @Autowired Destinatarios destinatarios;
    @Autowired JdbcTemplate db;
    @Autowired ProvaService provaService;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired StudentRepository alunos;
    @Autowired FriendshipRepository amizades;
    @Autowired EntityManager em;

    private final String disciplina = "Notificação " + UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);

    @Test
    void publicacaoParaAmigosAvisaSoOsAmigosEUmaVezSo() {
        Student autora = aluno(990002001L);
        Student amiga = aluno(990002002L);
        Student estranha = aluno(990002003L);
        amizade(autora, amiga);
        Prova prova = prova(autora, VisibilidadeProva.AMIGOS, null, null, 3, false, null);

        assertThat(avisos.avisarPublicacao(prova.getId())).isEqualTo(1);
        assertThat(avisos.avisarPublicacao(prova.getId())).as("a chave de deduplicação descarta a repetição").isZero();

        assertThat(doAluno(amiga)).singleElement().satisfies(n -> {
            assertThat(n.tipo()).isEqualTo("PROVA_PUBLICADA");
            assertThat(n.link()).isEqualTo("/client/provas/responder/" + prova.getId());
        });
        assertThat(doAluno(estranha)).isEmpty();
        assertThat(doAluno(autora)).isEmpty();
    }

    @Test
    void publicacaoOficialParaTodosNaoAvisaAAutora() {
        Student autora = aluno(990002011L);
        Student outra = aluno(990002012L);
        Prova prova = prova(autora, VisibilidadeProva.TODOS, null, null, 3, false, null);
        prova.tornarOficial();
        provas.saveAndFlush(prova);

        assertThat(avisos.avisarPublicacao(prova.getId())).isPositive();

        assertThat(doAluno(outra)).hasSize(1);
        assertThat(doAluno(autora)).isEmpty();
    }

    @Test
    void desafioDeAlunoAvisaSoOsAmigosDaAutora() {
        Student autora = aluno(990002013L);
        Student amiga = aluno(990002014L);
        Student outra = aluno(990002015L);
        amizade(autora, amiga);
        Prova prova = prova(autora, VisibilidadeProva.TODOS, null, null, 3, false, null);

        assertThat(avisos.avisarPublicacao(prova.getId())).isEqualTo(1);

        assertThat(doAluno(amiga)).hasSize(1);
        assertThat(doAluno(outra)).isEmpty();
    }

    @Test
    void aberturaEReivindicadaUmaVezSoENaoRepeteQuemJaFoiAvisado() {
        Student autora = aluno(990002021L);
        Student amiga = aluno(990002022L);
        amizade(autora, amiga);
        ZonedDateTime agora = ZonedDateTime.now(ClockConfig.FUSO).truncatedTo(ChronoUnit.MINUTES);
        ZonedDateTime haDezMinutos = agora.minusMinutes(10);
        ZonedDateTime haDuasHoras = agora.minusHours(2);
        Prova recente = prova(autora, VisibilidadeProva.AMIGOS, haDezMinutos.toLocalDate(),
                haDezMinutos.toLocalTime(), 3, false, null);
        Prova antiga = prova(autora, VisibilidadeProva.AMIGOS, haDuasHoras.toLocalDate(),
                haDuasHoras.toLocalTime(), 3, false, null);
        Prova futura = prova(autora, VisibilidadeProva.AMIGOS, agora.plusDays(1).toLocalDate(), null, 3, false, null);

        assertThat(avisos.provasRecemAbertas()).contains(recente.getId())
                .doesNotContain(antiga.getId(), futura.getId());

        assertThat(avisos.avisarAbertura(recente.getId())).isEqualTo(1);
        assertThat(avisos.avisarAbertura(recente.getId()))
                .as("a segunda instância não consegue reivindicar a prova").isZero();

        assertThat(avisos.avisarPublicacao(futura.getId())).isEqualTo(1);
        assertThat(avisos.avisarPublicacao(antiga.getId())).isEqualTo(1);
        assertThat(avisos.avisarAbertura(antiga.getId()))
                .as("publicada já aberta e aberta pelo job usam a mesma chave").isZero();

        assertThat(doAluno(amiga)).extracting(Linha::tipo).containsExactlyInAnyOrder(
                "PROVA_INICIADA", "PROVA_AGENDADA", "PROVA_PUBLICADA");
    }

    @Test
    void superacaoNaProvaAvisaCadaAmigoUmaVezSo() {
        Student ana = aluno(990002031L);
        Student bia = aluno(990002032L);
        Student caio = aluno(990002033L);
        Student estranho = aluno(990002034L);
        amizade(ana, bia);
        amizade(caio, ana);
        Prova prova = prova(UUID.randomUUID(), VisibilidadeProva.TODOS, null, null, 4, false, null);
        responder(prova, bia, 'B');
        responder(prova, estranho, 'B');
        responder(prova, caio, 'A');
        responder(prova, ana, 'A');

        assertThat(avisos.avisarSuperacaoNaProva(prova.getId(), ana.getId())).isEqualTo(1);
        assertThat(avisos.avisarSuperacaoNaProva(prova.getId(), ana.getId())).isZero();

        assertThat(doAluno(bia)).filteredOn(n -> "AMIGO_SUPEROU_PROVA".equals(n.tipo())).hasSize(1);
        assertThat(doAluno(caio)).as("empatou, não foi superado")
                .noneMatch(n -> "AMIGO_SUPEROU_PROVA".equals(n.tipo()));
        assertThat(doAluno(estranho)).isEmpty();
    }

    @Test
    void modoProvaAbertoNaoRevelaAPontuacaoPorAviso() {
        Student ana = aluno(990002041L);
        Student bia = aluno(990002042L);
        amizade(ana, bia);
        Prova prova = prova(UUID.randomUUID(), VisibilidadeProva.TODOS, null, null, 4, true, hoje.plusDays(3));
        responder(prova, bia, 'B');
        responder(prova, ana, 'A');

        assertThat(avisos.avisarSuperacaoNaProva(prova.getId(), ana.getId())).isZero();
        assertThat(superacao.avisar(ana.getId(), linhas(ana))).isZero();
    }

    @Test
    void superacaoNaSemanaAvisaQuemFicouParaTrasUmaVezPorSemana() {
        Student ana = aluno(990002051L);
        Student bia = aluno(990002052L);
        Student caio = aluno(990002053L);
        amizade(ana, bia);
        amizade(ana, caio);
        responder(prova(UUID.randomUUID(), VisibilidadeProva.TODOS, null, null, 3, false, null), bia, 'A');
        responder(prova(UUID.randomUUID(), VisibilidadeProva.TODOS, null, null, 5, false, null), ana, 'A');

        assertThat(superacao.avisar(ana.getId(), linhas(ana))).isEqualTo(1);
        assertThat(superacao.avisar(ana.getId(), linhas(ana))).isZero();

        assertThat(doAluno(bia)).filteredOn(n -> "AMIGO_SUPEROU_SEMANA".equals(n.tipo()))
                .singleElement().satisfies(n -> assertThat(n.chave()).startsWith("SUPEROU:" + ana.getId()));
        assertThat(doAluno(caio)).as("sem acertos na semana, não recebe aviso").isEmpty();
    }

    @Test
    void cadaAlunoSoLeEMarcaAsProprias() {
        Student autora = aluno(990002061L);
        Student ana = aluno(990002062L);
        Student bia = aluno(990002063L);
        amizade(autora, ana);
        avisos.avisarPublicacao(prova(autora, VisibilidadeProva.AMIGOS, null, null, 3, false, null).getId());
        avisos.avisarPublicacao(prova(autora, VisibilidadeProva.AMIGOS, null, null, 3, false, null).getId());
        var caixaDaAna = new Destinatario.Aluno(ana.getId());
        var caixaDaBia = new Destinatario.Aluno(bia.getId());
        List<Notificacao> lista = notificacoes.listar(caixaDaAna, null);
        assertThat(lista).hasSize(2);
        assertThat(notificacoes.naoLidas(caixaDaAna)).isEqualTo(2);

        notificacoes.marcarLida(caixaDaBia, lista.getFirst().id());
        assertThat(notificacoes.naoLidas(caixaDaAna)).as("o id de outra aluna não altera nada").isEqualTo(2);
        assertThat(notificacoes.listar(caixaDaBia, null)).isEmpty();

        notificacoes.marcarLida(caixaDaAna, lista.getFirst().id());
        em.clear();
        assertThat(notificacoes.naoLidas(caixaDaAna)).isEqualTo(1);
        assertThat(notificacoes.listar(caixaDaAna, 1)).hasSize(1);

        notificacoes.marcarTodasLidas(caixaDaAna);
        em.clear();
        assertThat(notificacoes.naoLidas(caixaDaAna)).isZero();
        assertThatThrownBy(() -> destinatarios.da(null)).isInstanceOf(AcessoNegadoException.class);
    }

    record Linha(String tipo, String link, String chave) {}

    private List<Linha> doAluno(Student aluno) {
        return db.query("select tipo, link, chave_dedup from notificacao where destinatario_id = uuid_to_bin(?) "
                        + "order by criada_em desc, id desc",
                (r, i) -> new Linha(r.getString(1), r.getString(2), r.getString(3)), aluno.getId().toString());
    }

    private List<DesempenhoRegistrado.Resposta> linhas(Student aluno) {
        return em.createQuery("select d from DesempenhoQuestao d where d.studentId = :a", DesempenhoQuestao.class)
                .setParameter("a", aluno.getId()).getResultStream()
                .map(d -> new DesempenhoRegistrado.Resposta(d.getId(), d.getStudentId(), d.getDia(), d.isAcertou(),
                        d.isRespondida(), d.getFonte() == FonteDesempenho.REVISAO)).toList();
    }

    private void amizade(Student de, Student para) {
        Friendship amizade = new Friendship(de.getId(), para.getId());
        amizade.accept();
        amizades.save(amizade);
    }

    private void responder(Prova prova, Student aluno, char letra) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(prova.getQuestoes().stream()
                .map(q -> new ProvaRespostaForm(q.getId(), letra)).toList()), aluno.getId());
    }

    private Prova prova(Student autora, VisibilidadeProva visibilidade, LocalDate abertura, java.time.LocalTime hora,
                        int questoes, boolean modoProva, LocalDate encerramento) {
        return prova(autora.getId(), visibilidade, abertura, hora, questoes, modoProva, encerramento);
    }

    /** Gabarito: todas A. */
    private Prova prova(UUID autora, VisibilidadeProva visibilidade, LocalDate abertura, java.time.LocalTime hora,
                        int questoes, boolean modoProva, LocalDate encerramento) {
        var lista = IntStream.range(0, questoes)
                .mapToObj(i -> new ProvaQuestaoForm("Q" + i, "a", "b", "c", "d", "e", 'A', null)).toList();
        var form = new ProvaForm("Prova " + disciplina, null, disciplina, PointsEnum.EASY, null, lista, abertura, hora,
                encerramento, null, visibilidade, null, null, modoProva);
        return provas.saveAndFlush(new Prova(form, autora, true));
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org")));
    }
}
