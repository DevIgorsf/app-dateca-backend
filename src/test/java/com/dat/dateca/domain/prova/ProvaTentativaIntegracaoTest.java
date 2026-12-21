package com.dat.dateca.domain.prova;

import com.dat.dateca.Contas;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.infra.config.ClockConfig;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Usa o MySQL do perfil dev; cada teste é desfeito no fim. O fim do tempo é simulado recuando o prazo gravado. */
@SpringBootTest
@Transactional
class ProvaTentativaIntegracaoTest {

    @Autowired ProvaService provaService;

    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired MontagemProvaService montagem;
    @Autowired ProvaSubmissaoRepository submissoes;

    @Test
    void montagemRespeitaAutorERetomadaCorrigeNaOrdemDoAluno() {
        var professor = new com.dat.dateca.domain.user.User(81L, "prof", "x", com.dat.dateca.domain.user.RoleEnum.PROFESSOR);
        var fonte = prova(null, false);
        fonte.registrarImportador(82L);
        var original = fonte.getQuestoes().getFirst();
        var item = new MontagemProvaService.Item(OrigemQuestao.PROVA, original.getId().toString());
        var pedido = new MontagemProvaService.Pedido("Montada", "Geral", PointsEnum.EASY, 30,
                null, null, false, true, List.of(item));
        assertThatThrownBy(() -> montagem.publicar(pedido, Contas.de(professor))).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        fonte.registrarImportador(81L);
        em.flush();
        UUID id = montagem.publicar(pedido, Contas.de(professor)).id();
        em.flush();
        em.clear();
        var aluno = aluno(990000779L);
        var apresentada = tentativas.iniciar(id, aluno.getId()).questoes().getFirst();
        assertThat(apresentada.id()).isNotEqualTo(original.getId());
        var textos = List.of(apresentada.alternativeA(), apresentada.alternativeB(), apresentada.alternativeC(),
                apresentada.alternativeD(), apresentada.alternativeE());
        assertThat(textos).containsExactlyInAnyOrder("a", "b", "c", "d", "e");
        char letra = (char) ('A' + textos.indexOf("a"));
        var resposta = new ProvaRespostaForm(apresentada.id(), letra);
        tentativas.salvarRascunho(id, new ProvaRascunhoForm(List.of(resposta)), aluno.getId());
        var retomada = tentativas.abrir(id, aluno.getId());
        assertThat(retomada.questoes().getFirst()).isEqualTo(apresentada);
        assertThat(retomada.tentativa().respostas()).containsExactly(resposta);
        var prova = provas.findById(id).orElseThrow();
        var q = prova.getQuestoes().getFirst();
        assertThat(java.util.stream.LongStream.range(1, 20)
                .mapToObj(i -> OrdemAlternativas.de(q, new UUID(0, i))).distinct().count()).isGreaterThan(1);
        acabarOTempo(prova, aluno, Duration.ofMinutes(3));
        var resultado = tentativas.resultado(id, aluno.getId());
        assertThat(resultado.acertos()).isEqualTo(1);
        assertThat(resultado.gabarito().getFirst().correctAnswer()).isEqualTo(letra);
        assertThat(resultado.gabarito().getFirst().respostaEscolhida()).isEqualTo(letra);
        assertThat(submissoes.findByProva_IdAndStudentId(id, aluno.getId()).orElseThrow()
                .getRespostas().getFirst().getRespostaEscolhida()).isEqualTo('A');
    }

    @Autowired ProvaRepository provas;
    @Autowired ProvaTentativaRepository tentativaRepository;
    @Autowired ProvaQuestaoRepository questoes;
    @Autowired StudentRepository alunos;
    @Autowired EntityManager em;

    @Test
    void provaComDuracaoSoMostraAsQuestoesDepoisDeIniciarEOPrazoNaoMuda() {
        Student aluno = aluno(990000701L);
        Prova prova = prova(30, false);

        ProvaAlunoDTO capa = tentativas.abrir(prova.getId(), aluno.getId());
        assertThat(capa.questoes()).isEmpty();
        assertThat(capa.tentativa()).isNull();
        assertThat(capa.totalQuestoes()).isEqualTo(2);
        assertThatThrownBy(() -> tentativas.responder(prova.getId(), respostas(prova, 'A', 'B'), aluno.getId()))
                .isInstanceOf(ProvaConflitoException.class).hasMessageContaining("Inicie");

        ProvaAlunoDTO iniciada = tentativas.iniciar(prova.getId(), aluno.getId());
        assertThat(iniciada.questoes()).hasSize(2);
        assertThat(Duration.between(iniciada.tentativa().iniciadoEm(), iniciada.tentativa().prazo()))
                .isEqualTo(Duration.ofMinutes(30));

        ProvaAlunoDTO deNovo = tentativas.iniciar(prova.getId(), aluno.getId());
        assertThat(deNovo.tentativa().prazo()).isEqualTo(iniciada.tentativa().prazo());
    }

    @Test
    void dentroDoPrazoValemAsRespostasEnviadasComQuestaoEmBranco() {
        Student aluno = aluno(990000702L);
        Prova prova = prova(30, false);
        tentativas.iniciar(prova.getId(), aluno.getId());

        UUID q1 = prova.getQuestoes().getFirst().getId();
        ProvaResultadoDTO resultado = tentativas.responder(prova.getId(),
                new ProvaResponderForm(List.of(new ProvaRespostaForm(q1, 'A'))), aluno.getId());

        assertThat(resultado.acertos()).isEqualTo(1);
        assertThat(resultado.gabarito()).hasSize(2);
        assertThat(resultado.envioAutomatico()).isFalse();
    }

    @Test
    void depoisDoPrazoValeORascunhoEAsRespostasEnviadasSaoIgnoradas() {
        Student aluno = aluno(990000703L);
        Prova prova = prova(30, false);
        tentativas.iniciar(prova.getId(), aluno.getId());
        UUID q1 = prova.getQuestoes().get(0).getId();
        tentativas.salvarRascunho(prova.getId(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(q1, 'A'))), aluno.getId());

        acabarOTempo(prova, aluno, PrazoResposta.TOLERANCIA.plusSeconds(1));

        assertThatThrownBy(() -> tentativas.salvarRascunho(prova.getId(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(q1, 'B'))), aluno.getId()))
                .isInstanceOf(ProvaConflitoException.class);
        ProvaResultadoDTO resultado = tentativas.responder(prova.getId(), respostas(prova, 'A', 'B'), aluno.getId());
        assertThat(resultado.envioAutomatico()).isTrue();
        assertThat(resultado.acertos()).isEqualTo(1);
        assertThat(resultado.gabarito().get(1).respostaEscolhida()).isNull();
    }

    @Test
    void dentroDaToleranciaAindaValemAsRespostasEnviadas() {
        Student aluno = aluno(990000704L);
        Prova prova = prova(30, false);
        tentativas.iniciar(prova.getId(), aluno.getId());

        acabarOTempo(prova, aluno, PrazoResposta.TOLERANCIA.minusSeconds(5));

        ProvaResultadoDTO resultado = tentativas.responder(prova.getId(), respostas(prova, 'A', 'B'), aluno.getId());
        assertThat(resultado.envioAutomatico()).isFalse();
        assertThat(resultado.acertos()).isEqualTo(2);
    }

    @Test
    void envioAutomaticoDaTentativaVencidaAconteceUmaVezSo() {
        Student aluno = aluno(990000705L);
        Prova prova = prova(30, false);
        tentativas.iniciar(prova.getId(), aluno.getId());
        acabarOTempo(prova, aluno, Duration.ofMinutes(5));
        UUID tentativa = tentativaRepository.findByProvaIdAndStudentId(prova.getId(), aluno.getId()).orElseThrow().getId();

        assertThat(tentativaRepository.idsVencidas(Instant.now().minus(PrazoResposta.TOLERANCIA))).contains(tentativa);
        assertThat(tentativas.finalizarSeVencida(tentativa)).isTrue();
        assertThat(tentativas.finalizarSeVencida(tentativa)).isFalse();

        ProvaResultadoDTO resultado = tentativas.resultado(prova.getId(), aluno.getId());
        assertThat(resultado.envioAutomatico()).isTrue();
        assertThat(resultado.acertos()).isZero();
        assertThatThrownBy(() -> tentativas.iniciar(prova.getId(), aluno.getId()))
                .isInstanceOf(ProvaConflitoException.class).hasMessageContaining("já respondeu");
    }

    @Test
    void modoProvaEscondeNotaGabaritoERankingAteOEncerramento() {
        Student aluno = aluno(990000706L);
        Prova prova = prova(null, true);
        tentativas.abrir(prova.getId(), aluno.getId());

        ProvaResultadoDTO resultado = tentativas.responder(prova.getId(), respostas(prova, 'A', 'B'), aluno.getId());

        assertThat(resultado.gabaritoDisponivel()).isFalse();
        assertThat(resultado.acertos()).isNull();
        assertThat(resultado.pontuacao()).isNull();
        assertThat(resultado.gabarito()).isEmpty();
        assertThat(resultado.totalQuestoes()).isEqualTo(2);
        assertThat(resultado.gabaritoLiberadoEm()).isEqualTo(prova.getDataEncerramento().plusDays(1).atStartOfDay());
        assertThat(tentativas.resultado(prova.getId(), aluno.getId()).gabarito()).isEmpty();
        assertThatThrownBy(() -> provaService.ranking(prova.getId(), aluno.getId()))
                .isInstanceOf(ProvaConflitoException.class);
    }

    @Test
    void modoProvaPrecisaDeEncerramento() {
        Student criador = aluno(990000707L);
        var form = new ProvaForm("Modo prova", null, "Geral", PointsEnum.EASY, null, questoes(), null, null, null,
                null, VisibilidadeProva.TODOS, null, null, true);

        assertThatThrownBy(() -> provaService.criar(form, criador.getId()))
                .isInstanceOf(ProvaInvalidaException.class).hasMessageContaining("encerramento");
    }

    @Test
    void resultadoDeOutroAlunoNaoExiste() {
        Student ana = aluno(990000708L);
        Student bia = aluno(990000709L);
        Prova prova = prova(null, false);
        tentativas.responder(prova.getId(), respostas(prova, 'A', 'B'), ana.getId());

        assertThatThrownBy(() -> tentativas.resultado(prova.getId(), bia.getId()))
                .isInstanceOf(ProvaNaoEncontradaException.class);
        assertThatThrownBy(() -> tentativas.resultado(prova.getId(), null))
                .isInstanceOf(ProvaAccessDeniedException.class);
    }

    @Test
    void quizNaoUsaQuestoesDeProvaComTempoOuEmModoProva() {
        Prova livre = prova(null, false);
        Prova cronometrada = prova(30, false);
        Prova modoProva = prova(null, true);
        for (Prova p : List.of(livre, cronometrada, modoProva)) p.tornarOficial();
        LocalDate hoje = LocalDate.now(ClockConfig.FUSO);
        LocalTime hora = LocalTime.now(ClockConfig.FUSO);

        assertThat(questoes.buscarParaQuiz(livre.getQuestoes().getFirst().getId(), hoje, hora, List.of(1L))).isPresent();
        assertThat(questoes.buscarParaQuiz(cronometrada.getQuestoes().getFirst().getId(), hoje, hora, List.of(1L))).isEmpty();
        assertThat(questoes.buscarParaQuiz(modoProva.getQuestoes().getFirst().getId(), hoje, hora, List.of(1L))).isEmpty();
    }

    /** Recua o início e o prazo da tentativa: o tempo acabou há {@code atraso}. */
    private void acabarOTempo(Prova prova, Student aluno, Duration atraso) {
        em.flush();
        Instant prazo = Instant.now().minus(atraso);
        em.createQuery("update ProvaTentativa t set t.prazo = :prazo, t.iniciadoEm = :inicio "
                        + "where t.provaId = :prova and t.studentId = :aluno")
                .setParameter("prazo", prazo)
                .setParameter("inicio", prazo.minus(Duration.ofMinutes(prova.getDuracaoMinutos())))
                .setParameter("prova", prova.getId())
                .setParameter("aluno", aluno.getId())
                .executeUpdate();
        em.clear();
    }

    private ProvaResponderForm respostas(Prova prova, char primeira, char segunda) {
        return new ProvaResponderForm(List.of(
                new ProvaRespostaForm(prova.getQuestoes().get(0).getId(), primeira),
                new ProvaRespostaForm(prova.getQuestoes().get(1).getId(), segunda)));
    }

    private static List<ProvaQuestaoForm> questoes() {
        return List.of(
                new ProvaQuestaoForm("Q1", "a", "b", "c", "d", "e", 'A', null),
                new ProvaQuestaoForm("Q2", "a", "b", "c", "d", "e", 'B', "Comentário"));
    }

    private Prova prova(Integer duracao, boolean modoProva) {
        var form = new ProvaForm("Prova", null, "Geral", PointsEnum.EASY, null, questoes(), null, null,
                LocalDate.now().plusDays(3), null, VisibilidadeProva.TODOS, null, duracao, modoProva);
        return provas.saveAndFlush(new Prova(form, UUID.randomUUID(), true));
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org")));
    }
}
