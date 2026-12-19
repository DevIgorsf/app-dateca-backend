package com.dat.dateca.importacao.application.dto;

import com.dat.dateca.importacao.domain.ExamDraft;
import com.dat.dateca.importacao.domain.ImportJob;

import com.dat.dateca.exam.domain.Exam;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public record ExamDraftReviewView(UUID importJobId, String title, String institution, Integer year, String edition,
                                   String subjectArea, List<QuestionDraftView> questions, UUID provaId) {

    public ExamDraftReviewView publicada(UUID id) {
        return new ExamDraftReviewView(importJobId, title, institution, year, edition, subjectArea, questions, id);
    }

    /** Usa os IDs do editor para comparar a publicação sem expor chaves do armazenamento. */
    public static ExamDraftReviewView comparacao(Exam exam, ImportJob job) {
        var figuras = new HashMap<String, UUID>();
        job.getExamDraft().getQuestions().forEach(q ->
                q.getImages().forEach(img -> figuras.put(img.getStorageKey(), img.getId())));
        var questions = exam.getQuestions().stream().map(q -> {
            var base = q.getSharedText();
            String texto = q.getStatement();
            if (base != null && texto.startsWith(base.text() + "\n\n")) {
                texto = texto.substring(base.text().length() + 2);
            }
            return new QuestionDraftView(q.getSourceDraftQuestionId() != null ? q.getSourceDraftQuestionId() : q.getId(),
                    q.getNumber(), texto, q.getCorrectAlternativeLabel() == null,
                    q.getCorrectAlternativeLabel(), q.getSourcePageNumber(), false,
                    q.getAlternatives().stream().map(a ->
                            new AlternativeDraftView(a.getId(), a.getLabel(), a.getAlternativeText())).toList(),
                    q.getImages().stream().map(img -> new QuestionImageView(
                            figuras.getOrDefault(img.getStorageKey(), img.getId()), img.getContentType(),
                            img.getAlternativeLabel())).toList(), q.getTopic(), base);
        }).toList();
        return new ExamDraftReviewView(job.getId(), exam.getTitle(), exam.getInstitution(), exam.getYear(),
                exam.getEdition(), exam.getSubjectArea(), questions, null);
    }

    public static ExamDraftReviewView from(ImportJob job) {
        ExamDraft draft = job.getExamDraft();
        List<QuestionDraftView> questions = draft.getQuestions().stream()
                .map(QuestionDraftView::from)
                .toList();
        return new ExamDraftReviewView(job.getId(), draft.getTitle(), draft.getInstitution(), draft.getYear(),
                draft.getEdition(), draft.getSubjectArea(), questions, null);
    }
}
