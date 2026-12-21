package com.dat.dateca.domain.desempenho;

import com.dat.dateca.questoes.contracts.QuestaoQuizRespondidaEvent;
import com.dat.dateca.avaliacoes.contracts.SimuladoFinalizadoEvent;
import com.dat.dateca.domain.caderno.QuestaoRevisadaEvent;
import com.dat.dateca.avaliacoes.contracts.ProvaRespondidaEvent;
import com.dat.dateca.aprendizado.contracts.DesempenhoRegistrado;
import com.dat.dateca.avaliacoes.contracts.EntregaDeProva;
import com.dat.dateca.avaliacoes.contracts.EntregasDeProva;
import com.dat.dateca.avaliacoes.contracts.QuestaoAplicada;
import com.dat.dateca.avaliacoes.contracts.QuestoesAplicadas;
import com.dat.dateca.questoes.contracts.Classificacoes;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DesempenhoService {

    private final DesempenhoQuestaoRepository desempenhoRepository;
    private final EntregasDeProva entregas;
    private final QuestoesAplicadas questoes;
    private final Clock clock;
    private final Classificacoes classificacoes;
    private final ApplicationEventPublisher eventos;

    /** Síncrono e na mesma transação de {@code responder}: a submissão e o desempenho são gravados juntos. */
    @EventListener
    public void aoResponderProva(ProvaRespondidaEvent evento) {
        registrarEntrega(entregas.entrega(evento.submissaoId())
                .orElseThrow(() -> new EntityNotFoundException("Submissão não encontrada: " + evento.submissaoId())));
    }

    /** Também síncrono: a resposta do quiz e o desempenho são gravados juntos. */
    @EventListener
    public void aoResponderQuiz(QuestaoQuizRespondidaEvent evento) {
        QuestaoAplicada questao = questoes.porId(evento.provaQuestaoId())
                .orElseThrow(() -> new EntityNotFoundException("Questão não encontrada: " + evento.provaQuestaoId()));
        // Cada resposta do quiz é uma tentativa própria: a mesma questão pode ser sorteada de novo.
        gravar(List.of(new DesempenhoQuestao(evento.studentId(), questao, evento.escolhida(),
                FonteDesempenho.QUIZ, UUID.randomUUID(), clock.instant(), clock.getZone())));
    }

    /** Revisão do caderno de erros: não entra em Minha evolução, mas conta como dia de estudo. */
    @EventListener
    public void aoRevisarQuestao(QuestaoRevisadaEvent evento) {
        QuestaoAplicada questao = questoes.porId(evento.provaQuestaoId())
                .orElseThrow(() -> new EntityNotFoundException("Questão não encontrada: " + evento.provaQuestaoId()));
        gravar(List.of(new DesempenhoQuestao(evento.studentId(), questao, evento.escolhida(),
                FonteDesempenho.REVISAO, UUID.randomUUID(), evento.revisadaEm(), clock.getZone())));
    }

    /**
     * Grava e avisa quem deriva dados das respostas, na mesma transação: primeiro o caderno de erros, depois os
     * outros módulos, que já leem o caderno atualizado.
     */
    private void gravar(List<DesempenhoQuestao> linhas) {
        var atuais = classificacoes.atuais(linhas.stream().map(DesempenhoQuestao::getProvaQuestaoId).toList());
        for (var linha : linhas) {
            var atual = atuais.get(linha.getProvaQuestaoId());
            if (atual != null) linha.classificar(atual);
        }
        desempenhoRepository.saveAll(linhas);
        if (!linhas.isEmpty()) {
            eventos.publishEvent(new DesempenhoRegistradoEvent(linhas));
            eventos.publishEvent(new DesempenhoRegistrado(linhas.stream().map(l -> new DesempenhoRegistrado.Resposta(
                    l.getId(), l.getStudentId(), l.getDia(), l.isAcertou(), l.isRespondida(),
                    l.getFonte() == FonteDesempenho.REVISAO)).toList()));
        }
    }

    /** Síncrono: o simulado finalizado e o desempenho são gravados juntos. */
    @EventListener
    public void aoFinalizarSimulado(SimuladoFinalizadoEvent evento) {
        if (desempenhoRepository.existsByFonteAndReferenciaId(FonteDesempenho.SIMULADO, evento.simuladoId())) {
            return;
        }
        List<DesempenhoQuestao> linhas = questoes.porIds(evento.respostas().keySet()).values().stream()
                .map(q -> new DesempenhoQuestao(evento.studentId(), q, evento.respostas().get(q.id()),
                        FonteDesempenho.SIMULADO, evento.simuladoId(), evento.finalizadoEm(), clock.getZone()))
                .toList();
        gravar(linhas);
    }

    /**
     * Grava uma linha por questão da prova. Idempotente: não faz nada se a entrega já foi registrada.
     *
     * @return quantas linhas foram gravadas
     */
    @Transactional
    public int registrarEntrega(EntregaDeProva entrega) {
        if (desempenhoRepository.existsByFonteAndReferenciaId(FonteDesempenho.PROVA, entrega.id())) {
            return 0;
        }
        List<DesempenhoQuestao> linhas = linhasDaEntrega(entrega, clock.getZone());
        gravar(linhas);
        return linhas.size();
    }

    /**
     * Converte uma entrega em linhas de desempenho.
     *
     * @param fusoAlunos fuso usado para calcular o dia da resposta
     * @return lista vazia quando a prova foi editada depois da entrega: a edição recria as questões com ids
     * novos, então as respostas não apontam mais para nenhuma questão atual e não dá para saber o tópico.
     */
    static List<DesempenhoQuestao> linhasDaEntrega(EntregaDeProva entrega, ZoneId fusoAlunos) {
        Map<UUID, Character> respostas = entrega.respostas();
        if (!respostas.isEmpty() && entrega.questoes().stream().noneMatch(q -> respostas.containsKey(q.id()))) {
            return List.of();
        }
        return entrega.questoes().stream()
                .map(q -> new DesempenhoQuestao(entrega.alunoId(), q, respostas.get(q.id()), FonteDesempenho.PROVA,
                        entrega.id(), entrega.respondidoEm(), fusoAlunos))
                .toList();
    }
}
