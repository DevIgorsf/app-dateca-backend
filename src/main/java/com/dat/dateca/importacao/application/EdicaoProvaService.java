package com.dat.dateca.importacao.application;

import com.dat.dateca.avaliacoes.contracts.PublicacaoExames;
import com.dat.dateca.avaliacoes.contracts.VersaoImportada;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.application.dto.ImageContent;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.domain.ImportJob;
import com.dat.dateca.importacao.domain.exceptions.ImportJobNotFoundException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class EdicaoProvaService {
    private final ImportJobs jobs;
    private final ImportJobApplicationService importacao;
    private final PublicacaoExames publicacao;

    public UUID disponibilizar(UUID examId) {
        var exame = publicacao.reservarExame(examId)
                .orElseThrow(() -> new ImportJobNotFoundException("Exame não encontrado."));
        if (exame.atividadeId() != null) return exame.atividadeId();
        return publicacao.criarAtividade(examId, importacao.revision(original(exame.importacaoId(), examId)));
    }

    public record Edicao(ExamDraftReviewView draft, boolean pdf, int versao, ExamDraftReviewView publicada) {}
    private record Origem(VersaoImportada prova, ImportJob job) {}

    /** A administração edita qualquer prova importada; o professor, só as de que é autor. */
    private Origem origem(ContaAutenticada conta, UUID id, boolean gravar) {
        var prova = (gravar ? publicacao.reservarVersao(id) : publicacao.versao(id))
                .orElseThrow(() -> new ImportJobNotFoundException("Prova não encontrada"));
        if (!prova.editavelPor(conta)) throw new AccessDeniedException("Esta prova não é sua.");
        if (!prova.importada()) throw new ImportJobStateConflictException("Prova sem importação vinculada.");
        if (prova.substituida()) {
            throw new ImportJobStateConflictException("Esta versão já foi substituída. Abra a versão atual para editar.");
        }
        return new Origem(prova, original(prova.importacaoId(), prova.exameId()));
    }

    /** A importação só acompanha a última publicação feita a partir dela. */
    private ImportJob original(UUID importacaoId, UUID exameId) {
        return jobs.findById(importacaoId)
                .filter(j -> j.isPublished() && exameId.equals(j.getPublishedExamId()))
                .orElseThrow(() -> new ImportJobStateConflictException("Importação original indisponível."));
    }

    @Transactional(readOnly = true)
    public Edicao abrir(ContaAutenticada conta, UUID id) {
        var origem = origem(conta, id, false);
        var job = origem.job();
        return new Edicao(ExamDraftReviewView.from(job), job.getFileSizeBytes() > 0, origem.prova().versao(),
                ExamDraftReviewView.comparacao(publicacao.exame(origem.prova().exameId()), job));
    }

    @Transactional(readOnly = true)
    public byte[] pdf(ContaAutenticada conta, UUID id) {
        return importacao.original(origem(conta, id, false).job().getId());
    }

    @Transactional(readOnly = true)
    public ImageContent imagem(ContaAutenticada conta, UUID id, UUID imagemId) {
        return importacao.getDraftImage(origem(conta, id, false).job().getId(), imagemId);
    }

    public ExamDraftReviewView anexar(ContaAutenticada conta, UUID id, UUID questaoId, MultipartFile file,
                                      Character alternativeLabel) throws IOException {
        return importacao.attachImage(origem(conta, id, true).job(), questaoId, file, alternativeLabel);
    }

    public ExamDraftReviewView salvar(ContaAutenticada conta, UUID id, UpdateExamDraftCommand comando, boolean aplicar) {
        var origem = origem(conta, id, true);
        var draft = importacao.updateDraft(origem.job(), comando);
        if (aplicar) {
            var request = importacao.revision(origem.job());
            var nova = publicacao.publicarVersao(request, origem.prova().provaId());
            origem.job().markPublished(nova.examId());
            return draft.publicada(nova.provaId());
        }
        return draft;
    }
}
