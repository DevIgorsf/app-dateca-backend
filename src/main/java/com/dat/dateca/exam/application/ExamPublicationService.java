package com.dat.dateca.exam.application;

import com.dat.dateca.avaliacoes.contracts.ExamPublicationRequest;
import com.dat.dateca.avaliacoes.contracts.ExamePublicado;
import com.dat.dateca.avaliacoes.contracts.ExameReservado;
import com.dat.dateca.avaliacoes.contracts.PublicacaoExames;
import com.dat.dateca.avaliacoes.contracts.PublishedExamResult;
import com.dat.dateca.avaliacoes.contracts.TextoBase;
import com.dat.dateca.avaliacoes.contracts.VersaoImportada;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.exam.domain.Exam;
import com.dat.dateca.exam.domain.ExamNotFoundException;
import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.exam.domain.ExamQuestionAlternative;
import com.dat.dateca.exam.domain.ExamQuestionImage;
import com.dat.dateca.shared.SharedText;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class ExamPublicationService implements PublicacaoExames {

    private final AcervoExames acervo;
    private final ProvaImportadaService atividades;

    @Override
    @Transactional
    public PublishedExamResult publicar(ExamPublicationRequest request) {
        return gravar(request, null);
    }

    @Override
    @Transactional
    public PublishedExamResult publicarVersao(ExamPublicationRequest request, UUID provaAnterior) {
        return gravar(request, acervo.travarProva(provaAnterior)
                .orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada")));
    }

    private PublishedExamResult gravar(ExamPublicationRequest request, Prova anterior) {
        Exam exam = new Exam(request.title(), request.institution(), request.year(), request.edition(),
                request.subjectArea(), request.publishedByUserId(), request.sourceImportJobId());
        populate(exam, request);
        acervo.gravar(exam);
        return new PublishedExamResult(exam.getId(),
                request.paraAlunos() ? atividades.gravar(exam, request, anterior) : null);
    }

    @Override
    @Transactional
    public UUID criarAtividade(UUID exameId, ExamPublicationRequest request) {
        return atividades.gravar(existente(exameId), request, null);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ExameReservado> reservarExame(UUID exameId) {
        return acervo.travarExame(exameId).map(exam ->
                new ExameReservado(exam.getSourceImportJobId(), acervo.atividadeDoExame(exameId).orElse(null)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VersaoImportada> versao(UUID provaId) {
        return acervo.prova(provaId).map(ExamPublicationService::versao);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<VersaoImportada> reservarVersao(UUID provaId) {
        return acervo.travarProva(provaId).map(ExamPublicationService::versao);
    }

    private static VersaoImportada versao(Prova prova) {
        Exam exam = prova.importadaComOrigem() ? prova.getQuestoes().getFirst().getOrigem().getExam() : null;
        return new VersaoImportada(prova.getId(), prova.getVersao(), prova.getProximaVersaoId() != null,
                exam == null ? null : exam.getId(), exam == null ? null : exam.getSourceImportJobId(),
                prova.getUsuarioImportadorId());
    }

    @Override
    @Transactional(readOnly = true)
    public ExamePublicado exame(UUID exameId) {
        Exam exam = existente(exameId);
        return new ExamePublicado(exam.getTitle(), exam.getInstitution(), exam.getYear(), exam.getEdition(),
                exam.getSubjectArea(), exam.getQuestions().stream().map(ExamPublicationService::questao).toList());
    }

    private static ExamePublicado.Questao questao(ExamQuestion q) {
        var base = q.getSharedText();
        return new ExamePublicado.Questao(q.getId(), q.getSourceDraftQuestionId(), q.getNumber(), q.getStatement(),
                q.getCorrectAlternativeLabel(), q.getSourcePageNumber(),
                q.getAlternatives().stream().map(a ->
                        new ExamePublicado.Alternativa(a.getId(), a.getLabel(), a.getAlternativeText())).toList(),
                q.getImages().stream().map(i -> new ExamePublicado.Imagem(i.getId(), i.getStorageKey(),
                        i.getContentType(), i.getAlternativeLabel())).toList(),
                q.getTopic(), base == null ? null : new TextoBase(base.groupId(), base.text()));
    }

    private Exam existente(UUID exameId) {
        return acervo.exame(exameId).orElseThrow(() -> new ExamNotFoundException("Exame não encontrado."));
    }

    private void populate(Exam exam, ExamPublicationRequest request) {
        for (ExamPublicationRequest.QuestionPublicationData questionData : request.questions()) {
            ExamQuestion question = new ExamQuestion(questionData.number(), questionData.statement(),
                    questionData.correctAlternativeLabel(), questionData.sourcePageNumber(), questionData.ordem());
            question.setSourceDraftQuestionId(questionData.draftQuestionId());
            question.setTopic(questionData.topic());
            var base = questionData.sharedText();
            question.setSharedText(base == null ? null : new SharedText(base.groupId(), base.text()));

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
