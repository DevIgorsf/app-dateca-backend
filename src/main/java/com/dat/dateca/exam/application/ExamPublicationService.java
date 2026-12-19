package com.dat.dateca.exam.application;

import com.dat.dateca.exam.domain.Exam;
import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.exam.domain.ExamQuestionAlternative;
import com.dat.dateca.exam.domain.ExamQuestionImage;
import com.dat.dateca.exam.infrastructure.persistence.ExamRepository;
import com.dat.dateca.importacao.domain.ports.ExamPublicationPort;
import com.dat.dateca.importacao.domain.ports.ExamPublicationRequest;
import com.dat.dateca.importacao.domain.ports.PublishedExamResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementa o contrato de publicação definido pelo módulo {@code importacao}
 * ({@link ExamPublicationPort}). A importação é a consumidora do caso de uso "publicar";
 * o módulo exam apenas fornece a implementação, mantendo os dois bounded contexts isolados.
 */
@Service
public class ExamPublicationService implements ExamPublicationPort {

    private final ExamRepository examRepository;

    private final ProvaImportadaService atividades;

    public ExamPublicationService(ExamRepository examRepository, ProvaImportadaService atividades) {
        this.atividades = atividades;
        this.examRepository = examRepository;
    }

    @Override
    @Transactional
    public PublishedExamResult publish(ExamPublicationRequest request) {
        return publicarVersao(request, null);
    }

    @Transactional
    public PublishedExamResult publicarVersao(ExamPublicationRequest request, com.dat.dateca.domain.prova.Prova anterior) {
        Exam exam = new Exam(request.title(), request.institution(), request.year(), request.edition(),
                request.subjectArea(), request.publishedByUserId(), request.sourceImportJobId());
        populate(exam, request);
        examRepository.save(exam);
        return new PublishedExamResult(exam.getId(),
                request.paraAlunos() ? atividades.gravar(exam, request, anterior) : null);
    }

    @Transactional
    public java.util.UUID criarAtividade(Exam exam, ExamPublicationRequest request) {
        return atividades.criar(exam, request);
    }

    private void populate(Exam exam, ExamPublicationRequest request) {
        for (ExamPublicationRequest.QuestionPublicationData questionData : request.questions()) {
            ExamQuestion question = new ExamQuestion(questionData.number(), questionData.statement(),
                    questionData.correctAlternativeLabel(), questionData.sourcePageNumber(), questionData.ordem());
            question.setSourceDraftQuestionId(questionData.draftQuestionId());
            question.setTopic(questionData.topic());
            question.setSharedText(questionData.sharedText());

            for (ExamPublicationRequest.AlternativePublicationData alternativeData : questionData.alternatives()) {
                question.addAlternative(new ExamQuestionAlternative(alternativeData.label(), alternativeData.text(), alternativeData.ordem()));
            }

            for (ExamPublicationRequest.ImagePublicationData imageData : questionData.images()) {
                var image = new ExamQuestionImage(imageData.storageKey(), imageData.contentType(), imageData.ordem());
                image.setAlternativeLabel(imageData.alternativeLabel());
                question.addImage(image);
            }

            exam.addQuestion(question);
        }

    }
}
