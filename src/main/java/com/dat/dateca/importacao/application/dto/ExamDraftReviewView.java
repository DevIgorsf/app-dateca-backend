package com.dat.dateca.importacao.application.dto;

import com.dat.dateca.importacao.domain.ExamDraft;
import com.dat.dateca.importacao.domain.ImportJob;

import com.dat.dateca.avaliacoes.contracts.ExamePublicado;
import com.dat.dateca.shared.SharedText;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

public record ExamDraftReviewView(UUID importJobId, String title, String institution, Integer year, String edition,
                                   String subjectArea, List<QuestionDraftView> questions, UUID provaId, Long segmentoId) {

    public ExamDraftReviewView publicada(UUID id) {
        return new ExamDraftReviewView(importJobId, title, institution, year, edition, subjectArea, questions, id, segmentoId);
    }

    /** Usa os IDs do editor para comparar a publicação sem expor chaves do armazenamento. */
    public static ExamDraftReviewView comparacao(ExamePublicado exam, ImportJob job) {
        var figuras = new HashMap<String, UUID>();
        job.getExamDraft().getQuestions().forEach(q ->
                q.getImages().forEach(img -> figuras.put(img.getStorageKey(), img.getId())));
        var questions = exam.questions().stream().map(q -> {
            var base = q.sharedText();
            String texto = q.statement();
            if (base != null && texto.startsWith(base.text() + "\n\n")) {
                texto = texto.substring(base.text().length() + 2);
            }
            return new QuestionDraftView(q.draftQuestionId() != null ? q.draftQuestionId() : q.id(),
                    q.number(), texto, q.correctAlternativeLabel() == null,
                    q.correctAlternativeLabel(), q.sourcePageNumber(), false,
                    q.alternatives().stream().map(a ->
                            new AlternativeDraftView(a.id(), a.label(), a.text())).toList(),
                    q.images().stream().map(img -> new QuestionImageView(
                            figuras.getOrDefault(img.storageKey(), img.id()), img.contentType(),
                            img.alternativeLabel())).toList(), q.topic(),
                    base == null ? null : new SharedText(base.groupId(), base.text()));
        }).toList();
        return new ExamDraftReviewView(job.getId(), exam.title(), exam.institution(), exam.year(),
                exam.edition(), exam.subjectArea(), questions, null, null);
    }

    public static ExamDraftReviewView from(ImportJob job) {
        ExamDraft draft = job.getExamDraft();
        List<QuestionDraftView> questions = draft.getQuestions().stream()
                .map(QuestionDraftView::from)
                .toList();
        return new ExamDraftReviewView(job.getId(), draft.getTitle(), draft.getInstitution(), draft.getYear(),
                draft.getEdition(), draft.getSubjectArea(), questions, null, draft.getSegmentoId());
    }
}
