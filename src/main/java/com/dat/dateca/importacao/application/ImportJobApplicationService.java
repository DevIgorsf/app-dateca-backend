package com.dat.dateca.importacao.application;

import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.AcessoContas;
import com.dat.dateca.avaliacoes.contracts.ExamPublicationRequest;
import com.dat.dateca.avaliacoes.contracts.PublicacaoExames;
import com.dat.dateca.avaliacoes.contracts.PublicacaoInvalida;
import com.dat.dateca.avaliacoes.contracts.PublishedExamResult;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.avaliacoes.contracts.TextoBase;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.application.dto.ImageContent;
import com.dat.dateca.importacao.application.dto.ImportJobStatusView;
import com.dat.dateca.importacao.application.dto.PublishResult;
import com.dat.dateca.importacao.application.dto.UpdateAlternativeDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateQuestionDraftCommand;
import com.dat.dateca.importacao.application.dto.UploadImportResult;
import com.dat.dateca.importacao.domain.AlternativeDraft;
import com.dat.dateca.importacao.domain.ExamDraft;
import com.dat.dateca.importacao.domain.ImportJob;
import com.dat.dateca.importacao.domain.QuestionDraft;
import com.dat.dateca.importacao.domain.QuestionImageDraft;
import com.dat.dateca.importacao.domain.exceptions.CorruptedPdfException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobNotFoundException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException;
import com.dat.dateca.importacao.domain.exceptions.UnsupportedFileTypeException;
import com.dat.dateca.importacao.domain.ports.ImportJobDispatcher;
import com.dat.dateca.importacao.domain.ports.PdfTextExtractionPort;
import com.dat.dateca.shared.storage.FileStoragePort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ImportJobApplicationService {

    private static final long MAX_FILE_SIZE_BYTES = 20L * 1024 * 1024;
    private static final int MAX_PAGES = 60;

    private final ImportJobs importJobRepository;
    private final FileStoragePort fileStoragePort;
    private final PdfTextExtractionPort pdfTextExtractionPort;
    private final ImportJobDispatcher importJobDispatcher;
    private final PublicacaoExames publicacao;
    private final SegmentosDoBanco segmentos;
    private final AcessoContas contas;

    public ImportJobApplicationService(ImportJobs importJobRepository,
                                        FileStoragePort fileStoragePort,
                                        PdfTextExtractionPort pdfTextExtractionPort,
                                        ImportJobDispatcher importJobDispatcher,
                                        PublicacaoExames publicacao,
                                        SegmentosDoBanco segmentos,
                                        AcessoContas contas) {
        this.importJobRepository = importJobRepository;
        this.fileStoragePort = fileStoragePort;
        this.pdfTextExtractionPort = pdfTextExtractionPort;
        this.importJobDispatcher = importJobDispatcher;
        this.publicacao = publicacao;
        this.segmentos = segmentos;
        this.contas = contas;
    }

    @Transactional
    public UploadImportResult startImport(MultipartFile file, Long createdByUserId) {
        ImportJob job = storePdf(file, createdByUserId);
        importJobRepository.save(job);
        dispatchAfterCommit(job.getId());
        return new UploadImportResult(job.getId(), job.getStatus());
    }

    private ImportJob storePdf(MultipartFile file, Long createdByUserId) {
        validateUpload(file);

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new CorruptedPdfException("Não foi possível ler o arquivo enviado");
        }

        int pageCount;
        try {
            pageCount = pdfTextExtractionPort.countPages(content);
        } catch (RuntimeException e) {
            throw new CorruptedPdfException("O arquivo enviado não é um PDF válido");
        }

        if (pageCount > MAX_PAGES) {
            throw new UnsupportedFileTypeException(
                    "A prova excede o limite de " + MAX_PAGES + " páginas suportado nesta versão");
        }

        String storageKey = fileStoragePort.store(content, file.getOriginalFilename());
        return new ImportJob(file.getOriginalFilename(), file.getSize(), storageKey, createdByUserId);
    }

    @Transactional
    public ExamDraftReviewView createDraft(String title, MultipartFile file, Long author) {
        if (title.isBlank() || title.length() > 255) {
            throw new PublicacaoInvalida("Informe um título com até 255 caracteres");
        }
        ImportJob job = file == null ? new ImportJob("Manual", 0, "", author) : storePdf(file, author);
        job.attachDraft(new ExamDraft(title.strip(), null, null, null, null, null));
        return ExamDraftReviewView.from(importJobRepository.saveAndFlush(job));
    }

    public record Summary(UUID id, String title, boolean pdf, int count) {}

    @Transactional(readOnly = true)
    public List<Summary> drafts(Long author) {
        return importJobRepository.findByCreatedByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(author)
                .stream().filter(ImportJob::isReadyForReview)
                .map(j -> new Summary(j.getId(), j.getExamDraft().getTitle(), j.getFileSizeBytes() > 0,
                        j.getExamDraft().getQuestions().size())).toList();
    }

    @Transactional(readOnly = true)
    public byte[] original(UUID id) {
        ImportJob job = getJobOrThrow(id);
        if (job.getFileSizeBytes() == 0) throw new ImportJobNotFoundException("Rascunho sem PDF");
        return fileStoragePort.load(job.getStorageKey());
    }

    @Transactional
    public ExamDraftReviewView attachImage(UUID id, UUID questionId, MultipartFile file, Character alternativeLabel) throws IOException {
        ImportJob job = getJobOrThrow(id);
        if (!job.isReadyForReview()) throw new ImportJobStateConflictException("Rascunho indisponível");
        return attachImage(job, questionId, file, alternativeLabel);
    }

    ExamDraftReviewView attachImage(ImportJob job, UUID questionId, MultipartFile file, Character alternativeLabel) throws IOException {
        QuestionDraft question = job.getExamDraft().getQuestions().stream()
                .filter(q -> q.getId().equals(questionId)).findFirst()
                .orElseThrow(() -> new ImportJobNotFoundException("Questão não encontrada"));
        if (alternativeLabel != null && question.getAlternatives().stream().noneMatch(a -> alternativeLabel.equals(a.getLabel()))) {
            throw new ImportJobStateConflictException("A alternativa selecionada não existe nesta questão.");
        }
        if (file.getSize() > 5 * 1024 * 1024) throw new UnsupportedFileTypeException("Imagem maior que 5 MB");
        try (var stream = javax.imageio.ImageIO.createImageInputStream(file.getInputStream())) {
            var readers = javax.imageio.ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new UnsupportedFileTypeException("Imagem inválida");
            var reader = readers.next();
            try {
                reader.setInput(stream);
                if (!"png".equalsIgnoreCase(reader.getFormatName())
                        || (long) reader.getWidth(0) * reader.getHeight(0) > 12000000) {
                    throw new UnsupportedFileTypeException("Use PNG de até 12 megapixels");
                }
                var bytes = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(reader.read(0), "png", bytes);
                String key = fileStoragePort.store(bytes.toByteArray(), "recorte.png");
                var image = new QuestionImageDraft(key, "image/png", question.getImages().size());
                image.setAlternativeLabel(alternativeLabel);
                question.addImage(image);
            } finally {
                reader.dispose();
            }
        }
        return ExamDraftReviewView.from(importJobRepository.saveAndFlush(job));
    }

    /**
     * Dispara o processamento assíncrono somente após o commit desta transação. Se disparássemos
     * ainda dentro dela, a thread do {@code importTaskExecutor} abriria a própria transação e faria
     * {@code findById} antes do commit — não enxergaria a linha recém-inserida (READ_COMMITTED) e
     * abortaria como "importação não encontrada". Sem transação ativa (ex.: teste unitário), cai
     * para o disparo direto.
     */
    private void dispatchAfterCommit(UUID importJobId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    importJobDispatcher.dispatch(importJobId);
                }
            });
        } else {
            importJobDispatcher.dispatch(importJobId);
        }
    }

    @Transactional(readOnly = true)
    public ImportJobStatusView getStatus(UUID jobId) {
        return ImportJobStatusView.from(getJobOrThrow(jobId));
    }

    @Transactional(readOnly = true)
    public ExamDraftReviewView getDraft(UUID jobId) {
        ImportJob job = getJobOrThrow(jobId);
        if (job.getExamDraft() == null) {
            throw new ImportJobStateConflictException("O rascunho ainda não está pronto para revisão");
        }
        return ExamDraftReviewView.from(job);
    }

    @Transactional
    public ExamDraftReviewView updateDraft(UUID jobId, UpdateExamDraftCommand command) {
        ImportJob job = getJobOrThrow(jobId);
        if (!job.isReadyForReview()) {
            throw new ImportJobStateConflictException("O rascunho só pode ser editado enquanto aguarda revisão");
        }

        // Só confere a mudança. Um segmento desativado depois não impede salvar o restante do rascunho.
        Long segmento = command.segmentoId();
        if (segmento != null && !segmento.equals(job.getExamDraft().getSegmentoId())) {
            segmentos.exigirDisponivel(segmento);
            job.getExamDraft().escolherSegmento(segmento);
        }
        return updateDraft(job, command);
    }

    ExamDraftReviewView updateDraft(ImportJob job, UpdateExamDraftCommand command) {
        ExamDraft draft = job.getExamDraft();
        draft.replaceMetadata(command.title(), command.institution(), command.year(), command.edition(), command.subjectArea());
        draft.replaceQuestions(buildQuestionDrafts(draft, command.questions()));

        importJobRepository.saveAndFlush(job);
        return ExamDraftReviewView.from(job);
    }

    @Transactional
    public PublishResult publish(UUID jobId, Long publishedByUserId) {
        return publish(jobId, publishedByUserId, false);
    }

    @Transactional
    public PublishResult publish(UUID jobId, Long publishedByUserId, boolean paraAlunos) {
        ImportJob job = getJobOrThrow(jobId);
        if (!job.isReadyForReview()) {
            throw new ImportJobStateConflictException("Só é possível publicar um rascunho que está aguardando revisão");
        }

        ExamDraft draft = job.getExamDraft();
        validateDraftForPublication(draft);
        if (draft.getSegmentoId() != null) segmentos.exigirDisponivel(draft.getSegmentoId());

        ExamPublicationRequest request = buildPublicationRequest(job, draft, publishedByUserId, paraAlunos, false);
        PublishedExamResult result = publicacao.publicar(request);

        job.markPublished(result.examId());
        importJobRepository.save(job);

        return new PublishResult(result.examId(), result.provaId());
    }

    @Transactional
    public void cancel(UUID jobId) {
        ImportJob job = getJobOrThrow(jobId);
        if (job.isPublished()) {
            throw new ImportJobStateConflictException("Uma importação já publicada não pode ser cancelada");
        }
        job.markCancelled();
        importJobRepository.save(job);
    }

    @Transactional(readOnly = true)
    public ImageContent getDraftImage(UUID jobId, UUID imageId) {
        ImportJob job = getJobOrThrow(jobId);
        if (job.getExamDraft() == null) {
            throw new ImportJobStateConflictException("O rascunho ainda não está pronto para revisão");
        }

        for (QuestionDraft question : job.getExamDraft().getQuestions()) {
            for (QuestionImageDraft image : question.getImages()) {
                if (image.getId().equals(imageId)) {
                    return new ImageContent(fileStoragePort.load(image.getStorageKey()), image.getContentType());
                }
            }
        }
        throw new ImportJobNotFoundException("Imagem não encontrada: " + imageId);
    }

    private List<QuestionDraft> buildQuestionDrafts(ExamDraft draft, List<UpdateQuestionDraftCommand> commands) {
        List<QuestionDraft> questions = new ArrayList<>();
        int ordem = 0;
        var textos = new java.util.HashMap<UUID, String>();
        for (UpdateQuestionDraftCommand questionCommand : commands) {
            var base = questionCommand.sharedText();
            if (base != null) {
                var anterior = textos.putIfAbsent(base.groupId(), base.text());
                if (anterior != null && !anterior.equals(base.text())) {
                    throw new ImportJobStateConflictException("O mesmo texto-base possui versões diferentes na prova.");
                }
            }
            QuestionDraft question = new QuestionDraft(questionCommand.number(), questionCommand.statement(),
                    questionCommand.annulled(), questionCommand.correctAlternativeLabel(),
                    questionCommand.sourcePageNumber(), questionCommand.needsReview(), ordem++);
            question.setTopic(questionCommand.topic());
            question.setSharedText(base);

            int altOrdem = 0;
            for (UpdateAlternativeDraftCommand alternativeCommand : questionCommand.alternatives()) {
                question.addAlternative(new AlternativeDraft(alternativeCommand.label(), alternativeCommand.text(), altOrdem++));
            }

            // A revisão altera o texto sem descartar as figuras extraídas do PDF.
            if (questionCommand.id() != null) {
                QuestionDraft original = draft.getQuestions().stream()
                        .filter(q -> questionCommand.id().equals(q.getId())).findFirst()
                        .orElseThrow(() -> new ImportJobStateConflictException("Recarregue o rascunho antes de salvar"));
                original.updateContent(question);
                if (questionCommand.imageIds() != null) {
                    original.getImages().removeIf(image -> !questionCommand.imageIds().contains(image.getId()));
                }
                assignImages(original, questionCommand);
                original.reorder(question.getOrdem());
                questions.add(original);
            } else {
                questions.add(question);
            }
        }
        return questions;
    }

    private void assignImages(QuestionDraft question, UpdateQuestionDraftCommand command) {
        // Clientes anteriores não enviam vínculos e devem preservar os existentes.
        if (command.alternatives().stream().allMatch(a -> a.imageIds() == null)) return;
        var labels = new java.util.HashMap<UUID, Character>();
        for (var alternative : command.alternatives()) {
            if (alternative.imageIds() == null) continue;
            for (UUID id : alternative.imageIds()) {
                if (labels.putIfAbsent(id, alternative.label()) != null) {
                    throw new ImportJobStateConflictException("Cada figura deve pertencer a uma única alternativa.");
                }
            }
        }
        for (var image : question.getImages()) {
            image.setAlternativeLabel(labels.remove(image.getId()));
        }
        if (!labels.isEmpty()) {
            throw new ImportJobStateConflictException("Confira as figuras da questão " + question.getNumber());
        }
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new UnsupportedFileTypeException("Nenhum arquivo enviado");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new UnsupportedFileTypeException("O arquivo excede o tamanho máximo de 20MB");
        }
        String contentType = file.getContentType();
        String filename = file.getOriginalFilename();
        boolean looksLikePdf = "application/pdf".equals(contentType)
                || (filename != null && filename.toLowerCase().endsWith(".pdf"));
        if (!looksLikePdf) {
            throw new UnsupportedFileTypeException("Apenas arquivos PDF são suportados");
        }
    }

    private void validateDraftForPublication(ExamDraft draft) {
        if (draft.getQuestions().isEmpty()) {
            throw new PublicacaoInvalida("A prova precisa ter ao menos uma questão para ser publicada");
        }
        for (QuestionDraft question : draft.getQuestions()) {
            if (question.getStatement() == null || question.getStatement().isBlank()) {
                throw new PublicacaoInvalida("A questão " + question.getNumber() + " está com o enunciado vazio");
            }
            if (question.isNeedsReview() || question.getAlternatives().stream()
                    .anyMatch(a -> a.getAlternativeText().isBlank() && question.getImages().stream()
                            .noneMatch(img -> a.getLabel().equals(img.getAlternativeLabel())))
                    || question.getImages().stream().anyMatch(img -> img.getAlternativeLabel() != null &&
                            question.getAlternatives().stream().noneMatch(a -> a.getLabel().equals(img.getAlternativeLabel())))) {
                throw new PublicacaoInvalida("Revise a questão " + question.getNumber());
            }
            if (question.getAlternatives().size() < 2) {
                throw new PublicacaoInvalida("A questão " + question.getNumber() + " precisa de ao menos 2 alternativas");
            }
        }
    }

    ExamPublicationRequest revision(ImportJob job) {
        validateDraftForPublication(job.getExamDraft());
        return buildPublicationRequest(job, job.getExamDraft(), job.getCreatedByUserId(), true, false);
    }

    /** Prova própria de quem importou, sem oferecê-la aos alunos. */
    ExamPublicationRequest devolucao(ImportJob job) {
        validateDraftForPublication(job.getExamDraft());
        return buildPublicationRequest(job, job.getExamDraft(), job.getCreatedByUserId(), true, true);
    }

    /** Primeiro problema que impede publicar o rascunho, ou nulo. */
    String impedimento(ImportJob job) {
        try {
            validateDraftForPublication(job.getExamDraft());
            return null;
        } catch (PublicacaoInvalida e) {
            return e.getMessage();
        }
    }

    private ExamPublicationRequest buildPublicationRequest(ImportJob job, ExamDraft draft, Long publishedByUserId, boolean paraAlunos,
                                                          boolean soDoAutor) {
        List<ExamPublicationRequest.QuestionPublicationData> questions = new ArrayList<>();
        for (QuestionDraft question : draft.getQuestions()) {
            List<ExamPublicationRequest.AlternativePublicationData> alternatives = question.getAlternatives().stream()
                    .map(a -> new ExamPublicationRequest.AlternativePublicationData(a.getLabel(), a.getAlternativeText(), a.getOrdem()))
                    .toList();

            List<ExamPublicationRequest.ImagePublicationData> images = question.getImages().stream()
                    .map(img -> new ExamPublicationRequest.ImagePublicationData(img.getStorageKey(), img.getContentType(), img.getOrdem(), img.getAlternativeLabel()))
                    .toList();

            // O banco de questões e os simulados também usam a questão isoladamente.
            var base = question.getSharedText();
            String enunciado = base == null ? question.getStatement() : base.text() + "\n\n" + question.getStatement();
            if (enunciado.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 65535) {
                throw new PublicacaoInvalida("Reduza o enunciado ou o texto-base da questão " + question.getNumber());
            }
            questions.add(new ExamPublicationRequest.QuestionPublicationData(
                    question.getNumber(), enunciado, question.isAnnulled() ? null : question.getCorrectAlternativeLabel(),
                    question.isAnnulled(),
                    question.getSourcePageNumber(), question.getOrdem(), alternatives, images, question.getTopic(),
                    base == null ? null : new TextoBase(base.groupId(), base.text()), question.getId()));
        }

        return new ExamPublicationRequest(job.getId(), draft.getTitle(), draft.getInstitution(), draft.getYear(),
                draft.getEdition(), draft.getSubjectArea(), publishedByUserId, paraAlunos, questions,
                draft.getSegmentoId() == null ? SegmentosDoBanco.PADRAO : draft.getSegmentoId(), soDoAutor);
    }

    /** Publicar e cancelar cabem ao dono. O rascunho de um professor segue {@link RascunhosDeProfessores}. */
    @Transactional(readOnly = true)
    public void verificarAutor(UUID jobId, long conta) {
        if (acessivel(jobId, conta).getCreatedByUserId() != conta) {
            throw new ImportJobStateConflictException("Este rascunho é de um professor. Decida o destino dele na Central de provas.");
        }
    }

    /** A administração também abre e corrige os rascunhos de professores, mas não os de outro administrador. */
    @Transactional(readOnly = true)
    public void verificarAcesso(UUID jobId, long conta) {
        acessivel(jobId, conta);
    }

    private ImportJob acessivel(UUID jobId, long conta) {
        ImportJob job = getJobOrThrow(jobId);
        if (job.getDeletedAt() != null || job.getCreatedByUserId() != conta && deAdministrador(job)) {
            throw new ImportJobNotFoundException("Importação não encontrada: " + jobId);
        }
        return job;
    }

    boolean deAdministrador(ImportJob job) {
        return contas.consultar(job.getCreatedByUserId()).filter(c -> c.papel() == Papel.ADMIN).isPresent();
    }

    private ImportJob getJobOrThrow(UUID jobId) {
        return importJobRepository.findById(jobId)
                .orElseThrow(() -> new ImportJobNotFoundException("Importação não encontrada: " + jobId));
    }
}
