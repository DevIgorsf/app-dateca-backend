package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.question.QuestaoQuizRespondidaEvent;
import com.dat.dateca.domain.simulado.SimuladoFinalizadoEvent;
import com.dat.dateca.domain.caderno.QuestaoRevisadaEvent;
import com.dat.dateca.domain.prova.ProvaRespondidaEvent;
import com.dat.dateca.domain.prova.ProvaResposta;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DesempenhoService {

    private final DesempenhoQuestaoRepository desempenhoRepository;
    private final ProvaSubmissaoRepository submissaoRepository;
    private final ProvaQuestaoRepository provaQuestaoRepository;
    private final Clock clock;
    private final com.dat.dateca.domain.question.TaxonomiaService taxonomia;
    private final ApplicationEventPublisher eventos;

    /** Síncrono e na mesma transação de {@code responder}: a submissão e o desempenho são gravados juntos. */
    @EventListener
    public void aoResponderProva(ProvaRespondidaEvent evento) {
        ProvaSubmissao submissao = submissaoRepository.findById(evento.submissaoId())
                .orElseThrow(() -> new EntityNotFoundException("Submissão não encontrada: " + evento.submissaoId()));
        registrarSubmissao(submissao);
    }

    /** Também síncrono: a resposta do quiz e o desempenho são gravados juntos. */
    @EventListener
    public void aoResponderQuiz(QuestaoQuizRespondidaEvent evento) {
        ProvaQuestao questao = provaQuestaoRepository.findById(evento.provaQuestaoId())
                .orElseThrow(() -> new EntityNotFoundException("Questão não encontrada: " + evento.provaQuestaoId()));
        // Cada resposta do quiz é uma tentativa própria: a mesma questão pode ser sorteada de novo.
        gravar(List.of(new DesempenhoQuestao(evento.studentId(), questao, evento.escolhida(),
                FonteDesempenho.QUIZ, UUID.randomUUID(), clock.instant(), clock.getZone())));
    }

    /** Revisão do caderno de erros: não entra em Minha evolução, mas conta como dia de estudo. */
    @EventListener
    public void aoRevisarQuestao(QuestaoRevisadaEvent evento) {
        ProvaQuestao questao = provaQuestaoRepository.findById(evento.provaQuestaoId())
                .orElseThrow(() -> new EntityNotFoundException("Questão não encontrada: " + evento.provaQuestaoId()));
        gravar(List.of(new DesempenhoQuestao(evento.studentId(), questao, evento.escolhida(),
                FonteDesempenho.REVISAO, UUID.randomUUID(), evento.revisadaEm(), clock.getZone())));
    }

    /** Grava e avisa quem deriva dados das respostas (caderno de erros), na mesma transação. */
    private void gravar(List<DesempenhoQuestao> linhas) {
        var atuais = taxonomia.atuais(linhas.stream().map(DesempenhoQuestao::getProvaQuestaoId).toList());
        for (var linha : linhas) {
            var atual = atuais.get(linha.getProvaQuestaoId());
            if (atual != null) linha.classificar(atual);
        }
        desempenhoRepository.saveAll(linhas);
        if (!linhas.isEmpty()) {
            eventos.publishEvent(new DesempenhoRegistradoEvent(linhas));
        }
    }

    /** Síncrono: o simulado finalizado e o desempenho são gravados juntos. */
    @EventListener
    public void aoFinalizarSimulado(SimuladoFinalizadoEvent evento) {
        if (desempenhoRepository.existsByFonteAndReferenciaId(FonteDesempenho.SIMULADO, evento.simuladoId())) {
            return;
        }
        List<DesempenhoQuestao> linhas = provaQuestaoRepository.findAllById(evento.respostas().keySet()).stream()
                .map(q -> new DesempenhoQuestao(evento.studentId(), q, evento.respostas().get(q.getId()),
                        FonteDesempenho.SIMULADO, evento.simuladoId(), evento.finalizadoEm(), clock.getZone()))
                .toList();
        gravar(linhas);
    }

    /**
     * Grava uma linha por questão da prova. Idempotente: não faz nada se a submissão já foi registrada.
     *
     * @return quantas linhas foram gravadas
     */
    @Transactional
    public int registrarSubmissao(ProvaSubmissao submissao) {
        if (desempenhoRepository.existsByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao.getId())) {
            return 0;
        }
        List<DesempenhoQuestao> linhas = linhasDaSubmissao(submissao, ZoneId.systemDefault(), clock.getZone());
        gravar(linhas);
        return linhas.size();
    }

    /**
     * Converte uma submissão em linhas de desempenho.
     *
     * @param fusoGravacao fuso em que {@code respondidoEm} foi gravado ({@code LocalDateTime.now()} da JVM)
     * @param fusoAlunos   fuso usado para calcular o dia da resposta
     * @return lista vazia quando a prova foi editada depois da submissão: a edição recria as questões com ids
     * novos, então as respostas não apontam mais para nenhuma questão atual e não dá para saber o tópico.
     */
    static List<DesempenhoQuestao> linhasDaSubmissao(ProvaSubmissao submissao, ZoneId fusoGravacao, ZoneId fusoAlunos) {
        Map<UUID, Character> respostas = new HashMap<>();
        for (ProvaResposta resposta : submissao.getRespostas()) {
            respostas.put(resposta.getProvaQuestaoId(), resposta.getRespostaEscolhida());
        }

        List<ProvaQuestao> questoes = submissao.getProva().getQuestoes();
        Set<UUID> idsAtuais = questoes.stream().map(ProvaQuestao::getId).collect(Collectors.toSet());
        if (!respostas.isEmpty() && respostas.keySet().stream().noneMatch(idsAtuais::contains)) {
            return List.of();
        }

        Instant respondidoEm = submissao.getRespondidoEm().atZone(fusoGravacao).toInstant();
        return questoes.stream()
                .map(questao -> new DesempenhoQuestao(submissao.getStudentId(), questao, respostas.get(questao.getId()),
                        FonteDesempenho.PROVA, submissao.getId(), respondidoEm, fusoAlunos))
                .toList();
    }
}
