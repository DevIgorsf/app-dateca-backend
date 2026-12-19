package com.dat.dateca.importacao.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.exam.application.ExamPublicationService;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.application.dto.ImageContent;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.domain.ImportJob;
import com.dat.dateca.importacao.infrastructure.persistence.ImportJobRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class EdicaoProvaService {
    private final ProvaRepository provas;
    private final com.dat.dateca.exam.infrastructure.persistence.ExamRepository exames;
    private final ImportJobRepository jobs;
    private final ImportJobApplicationService importacao;
    private final ExamPublicationService publicacao;

    public UUID disponibilizar(UUID examId) {
        var exam = exames.findLockedById(examId)
                .orElseThrow(() -> new EntityNotFoundException("Exame não encontrado."));
        var atividades = provas.atividadesDoExame(examId);
        if (!atividades.isEmpty()) return atividades.getFirst();
        var job = jobs.findById(exam.getSourceImportJobId())
                .filter(j -> j.isPublished() && examId.equals(j.getPublishedExamId()))
                .orElseThrow(() -> new ProvaConflitoException("Importação original indisponível."));
        return publicacao.criarAtividade(exam, importacao.revision(job));
    }

    public record Edicao(ExamDraftReviewView draft, boolean pdf, int versao, ExamDraftReviewView publicada) {}
    private record Origem(Prova prova, ImportJob job) {}

    private Origem origem(UUID id, boolean gravar) {
        var prova = (gravar ? provas.findLockedById(id) : provas.findById(id))
                .orElseThrow(() -> new EntityNotFoundException("Prova não encontrada"));
        if (!prova.importadaComOrigem()) throw new ProvaConflitoException("Prova sem importação vinculada.");
        if (prova.getProximaVersaoId() != null) {
            throw new ProvaConflitoException("Esta versão já foi substituída. Abra a versão atual para editar.");
        }
        var exam = prova.getQuestoes().getFirst().getOrigem().getExam();
        var job = jobs.findById(exam.getSourceImportJobId())
                .filter(j -> j.isPublished() && exam.getId().equals(j.getPublishedExamId()))
                .orElseThrow(() -> new ProvaConflitoException("Importação original indisponível."));
        return new Origem(prova, job);
    }

    @Transactional(readOnly = true)
    public Edicao abrir(UUID id) {
        var origem = origem(id, false);
        var job = origem.job();
        var exam = origem.prova().getQuestoes().getFirst().getOrigem().getExam();
        return new Edicao(ExamDraftReviewView.from(job), job.getFileSizeBytes() > 0, origem.prova().getVersao(),
                ExamDraftReviewView.comparacao(exam, job));
    }

    @Transactional(readOnly = true)
    public byte[] pdf(UUID id) {
        return importacao.original(origem(id, false).job().getId());
    }

    @Transactional(readOnly = true)
    public ImageContent imagem(UUID id, UUID imagemId) {
        return importacao.getDraftImage(origem(id, false).job().getId(), imagemId);
    }

    public ExamDraftReviewView anexar(UUID id, UUID questaoId, MultipartFile file, Character alternativeLabel) throws IOException {
        return importacao.attachImage(origem(id, true).job(), questaoId, file, alternativeLabel);
    }

    public ExamDraftReviewView salvar(UUID id, UpdateExamDraftCommand comando, boolean aplicar) {
        var origem = origem(id, true);
        var draft = importacao.updateDraft(origem.job(), comando);
        if (aplicar) {
            var request = importacao.revision(origem.job());
            var nova = publicacao.publicarVersao(request, origem.prova());
            origem.job().markPublished(nova.examId());
            return draft.publicada(nova.provaId());
        }
        return draft;
    }
}
