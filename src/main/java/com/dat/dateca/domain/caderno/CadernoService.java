package com.dat.dateca.domain.caderno;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoRegistradoEvent;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.shared.storage.FileStoragePort;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Caderno de erros com revisão espaçada (ver {@link Leitner}). */
@Service
@RequiredArgsConstructor
public class CadernoService {

    static final int LIMITE_REVISOES_POR_CHAMADA = 50;
    private static final int TAMANHO_ENUNCIADO = 160;

    private final CadernoItemRepository itens;
    private final ProvaQuestaoRepository provaQuestoes;
    private final FileStoragePort storage;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final com.dat.dateca.domain.question.TaxonomiaService taxonomia;

    /**
     * Toda resposta errada (prova, quiz ou simulado) entra no caderno ou volta para a caixa 1. Síncrono, na
     * transação que gravou as respostas. Revisões são tratadas em {@link #revisar}.
     */
    @EventListener
    public void aoRegistrarDesempenho(DesempenhoRegistradoEvent evento) {
        Map<UUID, ProvaQuestao> questoes = new HashMap<>();
        for (DesempenhoQuestao linha : evento.linhas()) {
            if (linha.isAcertou() || linha.getFonte() == FonteDesempenho.REVISAO) {
                continue;
            }
            ProvaQuestao questao = questoes.computeIfAbsent(linha.getProvaQuestaoId(),
                    id -> provaQuestoes.findById(id).orElse(null));
            if (questao != null) {
                registrarErro(linha, visivelAPartir(questao.getProva()));
            }
        }
    }

    /** Retira apenas o erro da entrega corrigida, preservando erros de outras fontes. */
    public void corrigirEntrega(DesempenhoQuestao linha, Prova prova, boolean correta) {
        if (linha.isAcertou() == correta) return;
        linha.corrigir(correta);
        if (!correta) {
            registrarErro(linha, visivelAPartir(prova));
            return;
        }
        var chave = CadernoItem.chave(linha.getProvaQuestaoId(), linha.getOrigemId());
        itens.findByStudentIdAndChaveQuestao(linha.getStudentId(), chave).ifPresent(item -> {
            if (item.getErros() <= 1) itens.delete(item);
            else item.retirarErro();
        });
    }

    /** Cria o item ou devolve o existente para a caixa 1. */
    void registrarErro(DesempenhoQuestao linha, LocalDate visivelAPartir) {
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
    public CadernoResumoDTO resumo(Student current) {
        return new CadernoResumoDTO(itens.contarParaRevisar(exigirAluno(current), hoje()));
    }

    @Transactional
    public RevisoesHojeDTO revisoesDeHoje(Student current) {
        UUID aluno = exigirAluno(current);
        List<RevisaoDTO> lista = new ArrayList<>();
        long total = 0;
        var itensHoje=itens.paraRevisar(aluno, hoje());
        var atuais=taxonomia.atuais(itensHoje.stream().map(CadernoItem::getProvaQuestaoId).toList());
        for (CadernoItem item : itensHoje) {
            ProvaQuestao questao = questaoAtual(item);
            if (questao == null) {
                continue;
            }
            total++;
            if (lista.size() < LIMITE_REVISOES_POR_CHAMADA) {
                lista.add(new RevisaoDTO(item.getId(), ProvaQuestaoAlunoDTO.de(questao, storage),
                        atuais.containsKey(questao.getId()) ? atuais.get(questao.getId()).getTopico() : item.getTopico(),
                        questao.getProva().getTitulo(), item.getCaixa(), item.getErros()));
            }
        }
        return new RevisoesHojeDTO(total, lista);
    }

    @Transactional
    public RevisaoResultadoDTO revisar(UUID itemId, RevisaoForm form, Student current) {
        UUID aluno = exigirAluno(current);
        CadernoItem item = itens.travarDoAluno(itemId, aluno)
                .orElseThrow(() -> new EntityNotFoundException("Item do caderno não encontrado: " + itemId));
        LocalDate hoje = hoje();
        if (!item.paraRevisar(hoje)) {
            throw new CadernoConflitoException("Esta questão não está para revisão hoje");
        }
        ProvaQuestao questao = questaoAtual(item);
        if (questao == null) {
            throw new CadernoConflitoException("Esta questão não existe mais");
        }
        if (!questao.possuiAlternativa(form.respostaEscolhida())) {
            throw new CadernoInvalidoException("Selecione uma alternativa válida");
        }

        Instant agora = clock.instant();
        boolean correta = item.revisar(questao.acertou(form.respostaEscolhida()), hoje, agora);
        eventos.publishEvent(new QuestaoRevisadaEvent(aluno, questao.getId(), form.respostaEscolhida(), agora));

        return new RevisaoResultadoDTO(correta, questao.getCorrectAnswer(), questao.getComment(), item.getCaixa(),
                item.getAcertosSeguidos(), item.getProximaRevisao(), item.getConcluidoEm() != null,
                itens.contarParaRevisar(aluno, hoje));
    }

    @Transactional
    public CadernoDTO listar(Student current, String topico) {
        UUID aluno = exigirAluno(current);
        LocalDate hoje = hoje();
        List<CadernoItem> ativos = itens.ativos(aluno, hoje, null);
        var atuais=taxonomia.atuais(ativos.stream().map(CadernoItem::getProvaQuestaoId).toList());
        Map<UUID, ProvaQuestao> questoes = provaQuestoes
                .findAllById(ativos.stream().map(CadernoItem::getProvaQuestaoId).toList()).stream()
                .collect(Collectors.toMap(ProvaQuestao::getId, Function.identity()));

        Map<String, List<CadernoItem>> porTopico = new LinkedHashMap<>();
        for (CadernoItem item : ativos) {
            if (!questoes.containsKey(item.getProvaQuestaoId())) {
                ProvaQuestao substituta = questaoAtual(item);
                if (substituta == null) {
                    continue;
                }
                questoes.put(substituta.getId(), substituta);
            }
            var ficha=atuais.get(item.getProvaQuestaoId());
            String nome=ficha==null ? item.getTopico() : ficha.getTopico();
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
                ProvaQuestao questao = questoes.get(item.getProvaQuestaoId());
                lista.add(new CadernoDTO.Item(item.getId(), resumir(questao.getStatement()),
                        questao.getProva().getTitulo(), item.getCaixa(), item.getAcertosSeguidos(),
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
    private ProvaQuestao questaoAtual(CadernoItem item) {
        Optional<ProvaQuestao> questao = provaQuestoes.findById(item.getProvaQuestaoId());
        if (questao.isEmpty() && item.getOrigemId() != null) {
            questao = provaQuestoes.findFirstByOrigem_Id(item.getOrigemId());
            questao.ifPresent(q -> item.trocarQuestao(q.getId()));
        }
        if (questao.isEmpty()) {
            itens.delete(item);
            return null;
        }
        return questao.get();
    }

    /** No modo prova, o erro só aparece no dia em que o gabarito é liberado. */
    private LocalDate visivelAPartir(Prova prova) {
        if (prova.isGabaritoDisponivel(clock) || prova.getGabaritoLiberadoEm() == null) {
            return null;
        }
        return prova.getGabaritoLiberadoEm().toLocalDate();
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

    private static UUID exigirAluno(Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos têm caderno de erros");
        }
        return current.getId();
    }
}
