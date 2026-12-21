package com.dat.dateca.domain.caderno;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoRegistradoEvent;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.shared.erro.AcessoNegadoException;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Caderno de erros com revisão espaçada (ver {@link Leitner}). */
@Service
@RequiredArgsConstructor
public class CadernoService {

    static final int LIMITE_REVISOES_POR_CHAMADA = 50;
    private static final int TAMANHO_ENUNCIADO = 160;

    private final CadernoItemRepository itens;
    private final QuestoesAplicadas questoesAplicadas;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final Classificacoes classificacoes;

    /**
     * Toda resposta errada (prova, quiz ou simulado) entra no caderno ou volta para a caixa 1. Síncrono, na
     * transação que gravou as respostas. Revisões são tratadas em {@link #revisar}.
     */
    @EventListener
    public void aoRegistrarDesempenho(DesempenhoRegistradoEvent evento) {
        List<DesempenhoQuestao> erros = evento.linhas().stream()
                .filter(l -> !l.isAcertou() && l.getFonte() != FonteDesempenho.REVISAO).toList();
        if (erros.isEmpty()) {
            return;
        }
        var questoes = questoesAplicadas.porIds(erros.stream().map(DesempenhoQuestao::getProvaQuestaoId).toList());
        for (DesempenhoQuestao linha : erros) {
            QuestaoAplicada questao = questoes.get(linha.getProvaQuestaoId());
            if (questao != null) {
                registrarErro(linha, questao.gabaritoVisivelEm());
            }
        }
    }

    /** Retira apenas o erro da entrega corrigida, preservando erros de outras fontes. */
    public void corrigirEntrega(DesempenhoQuestao linha, LocalDate visivelAPartir, boolean correta) {
        if (linha.isAcertou() == correta) return;
        linha.corrigir(correta);
        if (!correta) {
            registrarErro(linha, visivelAPartir);
            return;
        }
        var chave = CadernoItem.chave(linha.getProvaQuestaoId(), linha.getOrigemId());
        itens.findByStudentIdAndChaveQuestao(linha.getStudentId(), chave).ifPresent(item -> {
            if (item.getErros() <= 1) itens.delete(item);
            else item.retirarErro();
        });
    }

    /** Cria o item ou devolve o existente para a caixa 1. */
    public void registrarErro(DesempenhoQuestao linha, LocalDate visivelAPartir) {
        UUID chave = CadernoItem.chave(linha.getProvaQuestaoId(), linha.getOrigemId());
        Optional<CadernoItem> existente = itens.findByStudentIdAndChaveQuestao(linha.getStudentId(), chave);
        if (existente.isPresent()) {
            existente.get().registrarErro(linha.getProvaQuestaoId(), linha.getDia(), visivelAPartir);
        } else {
            itens.save(new CadernoItem(linha.getStudentId(), linha.getProvaQuestaoId(), linha.getOrigemId(),
                    linha.getTopico(), linha.getDisciplina(), linha.getDia(), visivelAPartir, clock.instant()));
        }
    }

    @Transactional(readOnly = true)
    public CadernoResumoDTO resumo(UUID current) {
        return new CadernoResumoDTO(itens.contarParaRevisar(exigirAluno(current), hoje()));
    }

    @Transactional
    public RevisoesHojeDTO revisoesDeHoje(UUID current) {
        UUID aluno = exigirAluno(current);
        List<RevisaoDTO> lista = new ArrayList<>();
        long total = 0;
        var itensHoje=itens.paraRevisar(aluno, hoje());
        var atuais=classificacoes.atuais(itensHoje.stream().map(CadernoItem::getProvaQuestaoId).toList());
        var questoes = questoesAplicadas.porIds(itensHoje.stream().map(CadernoItem::getProvaQuestaoId).toList());
        for (CadernoItem item : itensHoje) {
            QuestaoAplicada questao = questaoAtual(item, questoes);
            if (questao == null) {
                continue;
            }
            total++;
            if (lista.size() < LIMITE_REVISOES_POR_CHAMADA) {
                lista.add(new RevisaoDTO(item.getId(), questoesAplicadas.paraAluno(questao.id()).orElseThrow(),
                        atuais.containsKey(questao.id()) ? atuais.get(questao.id()).topico() : item.getTopico(),
                        questao.provaTitulo(), item.getCaixa(), item.getErros()));
            }
        }
        return new RevisoesHojeDTO(total, lista);
    }

    @Transactional
    public RevisaoResultadoDTO revisar(UUID itemId, RevisaoForm form, UUID current) {
        UUID aluno = exigirAluno(current);
        CadernoItem item = itens.travarDoAluno(itemId, aluno)
                .orElseThrow(() -> new EntityNotFoundException("Item do caderno não encontrado: " + itemId));
        LocalDate hoje = hoje();
        if (!item.paraRevisar(hoje)) {
            throw new CadernoConflitoException("Esta questão não está para revisão hoje");
        }
        QuestaoAplicada questao = questaoAtual(item, questoesAplicadas.porIds(List.of(item.getProvaQuestaoId())));
        if (questao == null) {
            throw new CadernoConflitoException("Esta questão não existe mais");
        }
        if (!questao.possuiAlternativa(form.respostaEscolhida())) {
            throw new CadernoInvalidoException("Selecione uma alternativa válida");
        }

        Instant agora = clock.instant();
        boolean correta = item.revisar(questao.acertou(form.respostaEscolhida()), hoje, agora);
        eventos.publishEvent(new QuestaoRevisadaEvent(aluno, questao.id(), form.respostaEscolhida(), agora));

        return new RevisaoResultadoDTO(correta, questao.gabarito(), questao.comentario(), item.getCaixa(),
                item.getAcertosSeguidos(), item.getProximaRevisao(), item.getConcluidoEm() != null,
                itens.contarParaRevisar(aluno, hoje));
    }

    @Transactional
    public CadernoDTO listar(UUID current, String topico) {
        UUID aluno = exigirAluno(current);
        LocalDate hoje = hoje();
        List<CadernoItem> ativos = itens.ativos(aluno, hoje, null);
        var atuais=classificacoes.atuais(ativos.stream().map(CadernoItem::getProvaQuestaoId).toList());
        Map<UUID, QuestaoAplicada> questoes = questoesAplicadas
                .porIds(ativos.stream().map(CadernoItem::getProvaQuestaoId).toList());

        Map<String, List<CadernoItem>> porTopico = new LinkedHashMap<>();
        for (CadernoItem item : ativos) {
            if (!questoes.containsKey(item.getProvaQuestaoId())) {
                QuestaoAplicada substituta = questaoAtual(item, questoes);
                if (substituta == null) {
                    continue;
                }
                questoes.put(substituta.id(), substituta);
            }
            var ficha=atuais.get(item.getProvaQuestaoId());
            String nome=ficha==null ? item.getTopico() : ficha.topico();
            if (topico==null || topico.isBlank() || nome.equals(topico))
                porTopico.computeIfAbsent(nome, k -> new ArrayList<>()).add(item);
        }

        List<CadernoDTO.Topico> topicos = new ArrayList<>();
        long totalHoje = 0;
        long totalAtivos = 0;
        for (var entrada : porTopico.entrySet()) {
            List<Long> porCaixa = new ArrayList<>(List.of(0L, 0L, 0L, 0L));
            long paraHoje = 0;
            List<CadernoDTO.Item> lista = new ArrayList<>();
            for (CadernoItem item : entrada.getValue()) {
                porCaixa.set(item.getCaixa() - 1, porCaixa.get(item.getCaixa() - 1) + 1);
                if (item.paraRevisar(hoje)) {
                    paraHoje++;
                }
                QuestaoAplicada questao = questoes.get(item.getProvaQuestaoId());
                lista.add(new CadernoDTO.Item(item.getId(), resumir(questao.enunciado()),
                        questao.provaTitulo(), item.getCaixa(), item.getAcertosSeguidos(),
                        item.getProximaRevisao(), item.getErros()));
            }
            totalHoje += paraHoje;
            totalAtivos += lista.size();
            topicos.add(new CadernoDTO.Topico(entrada.getKey(), lista.size(), paraHoje, porCaixa, lista));
        }
        topicos.sort((a, b) -> Long.compare(b.total(), a.total()));
        return new CadernoDTO(totalAtivos, totalHoje, itens.countByStudentIdAndConcluidoEmIsNotNull(aluno), topicos);
    }

    /**
     * Questão a mostrar. Se a prova foi editada (ids novos) ou excluída, procura outra questão com a mesma origem;
     * sem origem, o item sai do caderno.
     */
    private QuestaoAplicada questaoAtual(CadernoItem item, Map<UUID, QuestaoAplicada> questoes) {
        QuestaoAplicada questao = questoes.get(item.getProvaQuestaoId());
        if (questao == null && item.getOrigemId() != null) {
            questao = questoesAplicadas.porOrigem(item.getOrigemId()).orElse(null);
            if (questao != null) {
                item.trocarQuestao(questao.id());
            }
        }
        if (questao == null) {
            itens.delete(item);
        }
        return questao;
    }

    private LocalDate hoje() {
        return LocalDate.now(clock);
    }

    private static String resumir(String texto) {
        if (texto == null) {
            return "";
        }
        String limpo = texto.strip().replaceAll("\\s+", " ");
        return limpo.length() <= TAMANHO_ENUNCIADO ? limpo : limpo.substring(0, TAMANHO_ENUNCIADO - 1) + "…";
    }

    private static UUID exigirAluno(UUID current) {
        if (current == null) {
            throw new AcessoNegadoException("Apenas alunos têm caderno de erros");
        }
        return current;
    }
}
