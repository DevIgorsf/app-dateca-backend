package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.PrazoResposta;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaResponderForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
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

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Usa o MySQL do perfil dev; cada teste é desfeito no fim. Disciplina com sufixo aleatório isola dos dados reais. */
@SpringBootTest
@Transactional
class SimuladoIntegracaoTest {

    @Autowired SimuladoService simuladoService;
    @Autowired SimuladoRepository simulados;
    @Autowired ProvaService provaService;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired ProvaRepository provas;
    @Autowired ProvaSubmissaoRepository submissoes;
    @Autowired StudentRepository alunos;
    @Autowired DesempenhoQuestaoRepository desempenho;
    @Autowired EntityManager em;

    private final String disciplina = "Simulado " + UUID.randomUUID().toString().substring(0, 8);
    private final LocalDate hoje = LocalDate.now(ClockConfig.FUSO);

    @Test
    void soEntramQuestoesComGabaritoJaLiberadoParaOAluno() {
        Student aluno = aluno(990000801L);
        Prova encerrada = prova("Encerrada", hoje.minusDays(2), false);
        Prova respondida = prova("Respondida", hoje.plusDays(2), false);
        Prova modoProvaRespondida = prova("Modo prova", hoje.plusDays(2), true);
        prova("Ativa", hoje.plusDays(2), false);
        responder(respondida, aluno);
        responder(modoProvaRespondida, aluno);

        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 50, null), aluno.getId());

        assertThat(simulado.questoes()).extracting(SimuladoDTO.Questao::origem)
                .containsExactlyInAnyOrder("Encerrada", "Respondida");
        assertThat(simulado.questoes()).allSatisfy(q -> {
            assertThat(q.correctAnswer()).isNull();
            assertThat(q.correta()).isNull();
        });
        assertThat(simuladoService.opcoes(aluno.getId(), disciplina).questoesDisponiveis()).isEqualTo(2);
        assertThat(encerrada.isPublicada()).isTrue();
    }

    @Test
    void semQuestoesLiberadasNaoCriaSimulado() {
        Student aluno = aluno(990000802L);
        prova("Ativa", hoje.plusDays(2), false);

        assertThatThrownBy(() -> simuladoService.criar(new SimuladoForm(disciplina, null, 10, null), aluno.getId()))
                .isInstanceOf(SimuladoConflitoException.class);
    }

    @Test
    void dentroDoTempoValemAsRespostasEnviadasEDesempenhoEGravado() {
        Student aluno = aluno(990000803L);
        prova("Encerrada", hoje.minusDays(1), false);
        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 10, 20), aluno.getId());
        UUID questao = simulado.questoes().getFirst().questao().id();
        long submissoesAntes = submissoes.count();

        SimuladoDTO finalizado = simuladoService.finalizar(simulado.id(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(questao, 'A'))), aluno.getId());

        assertThat(finalizado.finalizado()).isTrue();
        assertThat(finalizado.envioAutomatico()).isFalse();
        assertThat(finalizado.acertos()).isEqualTo(1);
        assertThat(finalizado.questoes().getFirst().correctAnswer()).isEqualTo('A');
        assertThat(desempenho.findByFonteAndReferenciaId(FonteDesempenho.SIMULADO, simulado.id())).hasSize(1);
        assertThat(submissoes.count()).as("simulado não gera submissão de prova").isEqualTo(submissoesAntes);
        assertThatThrownBy(() -> simuladoService.finalizar(simulado.id(), new ProvaRascunhoForm(List.of()), aluno.getId()))
                .isInstanceOf(SimuladoConflitoException.class);
    }

    @Test
    void depoisDoTempoValeSoORascunho() {
        Student aluno = aluno(990000804L);
        prova("Encerrada", hoje.minusDays(1), false);
        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 10, 20), aluno.getId());
        UUID questao = simulado.questoes().getFirst().questao().id();
        simuladoService.salvarRascunho(simulado.id(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(questao, 'B'))), aluno.getId());

        acabarOTempo(simulado.id(), PrazoResposta.TOLERANCIA.plusSeconds(1));

        assertThatThrownBy(() -> simuladoService.salvarRascunho(simulado.id(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(questao, 'A'))), aluno.getId()))
                .isInstanceOf(SimuladoConflitoException.class);
        SimuladoDTO finalizado = simuladoService.finalizar(simulado.id(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(questao, 'A'))), aluno.getId());
        assertThat(finalizado.envioAutomatico()).isTrue();
        assertThat(finalizado.acertos()).isZero();
        assertThat(finalizado.questoes().getFirst().respostaEscolhida()).isEqualTo('B');
    }

    @Test
    void dentroDaToleranciaAindaAceitaAsRespostas() {
        Student aluno = aluno(990000805L);
        prova("Encerrada", hoje.minusDays(1), false);
        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 10, 20), aluno.getId());
        UUID questao = simulado.questoes().getFirst().questao().id();

        acabarOTempo(simulado.id(), PrazoResposta.TOLERANCIA.minusSeconds(5));

        SimuladoDTO finalizado = simuladoService.finalizar(simulado.id(),
                new ProvaRascunhoForm(List.of(new ProvaRespostaForm(questao, 'A'))), aluno.getId());
        assertThat(finalizado.envioAutomatico()).isFalse();
        assertThat(finalizado.acertos()).isEqualTo(1);
    }

    @Test
    void simuladoVencidoEEnviadoUmaVezSoEAoAbrir() {
        Student aluno = aluno(990000806L);
        prova("Encerrada", hoje.minusDays(1), false);
        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 10, 20), aluno.getId());
        acabarOTempo(simulado.id(), Duration.ofMinutes(2));

        assertThat(simulados.idsVencidos(Instant.now().minus(PrazoResposta.TOLERANCIA))).contains(simulado.id());
        SimuladoDTO aberto = simuladoService.buscar(simulado.id(), aluno.getId());
        assertThat(aberto.finalizado()).isTrue();
        assertThat(aberto.envioAutomatico()).isTrue();
        assertThat(simuladoService.finalizarSeVencido(simulado.id())).isFalse();
        em.flush();
        assertThat(desempenho.findByFonteAndReferenciaId(FonteDesempenho.SIMULADO, simulado.id())).hasSize(1);
    }

    @Test
    void outroAlunoNaoVeORefazerCriaOutroSimulado() {
        Student ana = aluno(990000807L);
        Student bia = aluno(990000808L);
        prova("Encerrada", hoje.minusDays(1), false);
        SimuladoDTO simulado = simuladoService.criar(new SimuladoForm(disciplina, null, 10, null), ana.getId());

        assertThatThrownBy(() -> simuladoService.buscar(simulado.id(), bia.getId()))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> simuladoService.refazer(simulado.id(), bia.getId()))
                .isInstanceOf(EntityNotFoundException.class);

        SimuladoDTO refeito = simuladoService.refazer(simulado.id(), ana.getId());
        assertThat(refeito.id()).isNotEqualTo(simulado.id());
        assertThat(refeito.questoes()).extracting(q -> q.questao().id())
                .containsExactlyElementsOf(simulado.questoes().stream().map(q -> q.questao().id()).toList());
        assertThat(simuladoService.listar(ana.getId())).hasSize(2);
        assertThat(simuladoService.listar(bia.getId())).isEmpty();
    }

    private void acabarOTempo(UUID simulado, Duration atraso) {
        em.flush();
        Instant prazo = Instant.now().minus(atraso);
        em.createQuery("update Simulado s set s.prazo = :prazo where s.id = :id")
                .setParameter("prazo", prazo).setParameter("id", simulado).executeUpdate();
        em.clear();
    }

    private void responder(Prova prova, Student aluno) {
        tentativas.responder(prova.getId(), new ProvaResponderForm(List.of(
                new ProvaRespostaForm(prova.getQuestoes().getFirst().getId(), 'A'))), aluno.getId());
    }

    private Prova prova(String titulo, LocalDate encerramento, boolean modoProva) {
        var form = new ProvaForm(titulo, null, disciplina, PointsEnum.EASY, null,
                List.of(new ProvaQuestaoForm(titulo, "a", "b", "c", null, null, 'A', "Porque sim")),
                hoje.minusDays(10), null, encerramento, null, VisibilidadeProva.TODOS, null, null,
                modoProva);
        var prova = new Prova(form, UUID.randomUUID(), true);
        prova.tornarOficial();
        return provas.saveAndFlush(prova);
    }

    private Student aluno(long matricula) {
        return alunos.save(new Student(new StudentCadastro(matricula, "Aluno " + matricula, "1",
                matricula + "@example.org")));
    }
}
