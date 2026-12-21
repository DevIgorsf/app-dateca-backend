package com.dat.dateca.importacao.application;

import java.util.List;
import com.dat.dateca.avaliacoes.contracts.PublicacaoExames;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.domain.AlternativeDraft;
import com.dat.dateca.importacao.domain.QuestionDraft;
import com.dat.dateca.importacao.domain.QuestionImageDraft;
import com.dat.dateca.importacao.domain.exceptions.ImportJobNotFoundException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException;
import com.dat.dateca.questoes.contracts.BancoReutilizavel;
import com.dat.dateca.questoes.contracts.ImagemDeQuestao;
import com.dat.dateca.questoes.contracts.QuestaoReutilizavel;
import com.dat.dateca.shared.SharedText;
import com.dat.dateca.shared.storage.FileStoragePort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;

/** Copia uma questão do banco para um rascunho. A cópia nasce marcada para revisão e independente da original. */
@Service
@RequiredArgsConstructor
public class ReusoDeQuestoes {
    private final BancoReutilizavel banco;
    private final PublicacaoExames publicacao;
    private final ImportJobs jobs;
    private final FileStoragePort arquivos;

    /** @param provaId prova em edição; nulo quando o rascunho ainda não foi publicado */
    @Transactional
    public ExamDraftReviewView copiar(ContaAutenticada conta, String questao, UUID jobId, UUID provaId) {
        banco.autorizar(conta, List.of(questao));
        if (provaId != null) exigirVersaoAtual(conta, jobId, provaId);
        var job = jobs.findById(jobId).orElseThrow(() -> new ImportJobNotFoundException("Importação não encontrada: " + jobId));
        if (provaId == null && (!job.isReadyForReview()
                || !Long.valueOf(conta.contaId()).equals(job.getCreatedByUserId()))) {
            throw new AccessDeniedException("Rascunho indisponível.");
        }
        var draft = job.getExamDraft();
        int numero = draft.getQuestions().stream().map(QuestionDraft::getNumber).filter(Objects::nonNull)
                .max(Integer::compare).orElse(0) + 1;
        draft.addQuestion(rascunho(banco.obter(questao), numero, draft.getQuestions().size()));
        return ExamDraftReviewView.from(jobs.saveAndFlush(job));
    }

    private void exigirVersaoAtual(ContaAutenticada conta, UUID jobId, UUID provaId) {
        if (conta.papel() != Papel.ADMIN) throw new AccessDeniedException("Edição restrita.");
        var prova = publicacao.reservarVersao(provaId)
                .orElseThrow(() -> new ImportJobNotFoundException("Prova não encontrada"));
        if (!prova.importada() || prova.substituida() || !jobId.equals(prova.importacaoId())) {
            throw new ImportJobStateConflictException("Abra a versão atual da prova.");
        }
    }

    private QuestionDraft rascunho(QuestaoReutilizavel q, int numero, int ordem) {
        var nova = new QuestionDraft(numero, q.enunciado(), false, q.gabarito(), null, true, ordem);
        if (q.textoBase() != null) nova.setSharedText(new SharedText(UUID.randomUUID(), q.textoBase()));
        nova.setTopic(q.topico());
        for (var a : q.alternativas()) {
            nova.addAlternative(new AlternativeDraft(a.letra(), a.texto(), nova.getAlternatives().size()));
        }
        for (var imagem : q.imagens()) nova.addImage(imagem(imagem, nova.getImages().size()));
        return nova;
    }

    private QuestionImageDraft imagem(ImagemDeQuestao imagem, int ordem) {
        if (imagem.chave() != null) {
            var copia = new QuestionImageDraft(imagem.chave(), imagem.contentType(), ordem);
            copia.setAlternativeLabel(imagem.alternativa());
            return copia;
        }
        byte[] dados = imagem.conteudo();
        boolean png = dados.length >= 4 && dados[0] == (byte) 0x89 && dados[1] == 'P' && dados[2] == 'N' && dados[3] == 'G';
        return new QuestionImageDraft(arquivos.store(dados, png ? "banco.png" : "banco.jpg"),
                png ? "image/png" : "image/jpeg", ordem);
    }
}
