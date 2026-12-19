package com.dat.dateca.importacao.domain.ports;

import java.util.List;
import com.dat.dateca.shared.SharedText;
import java.util.UUID;

public record ExamPublicationRequest(UUID sourceImportJobId, String title, String institution, Integer year,
                                      String edition, String subjectArea, Long publishedByUserId, boolean paraAlunos,
                                      List<QuestionPublicationData> questions) {

    public record QuestionPublicationData(int number, String statement, Character correctAlternativeLabel, boolean annulled,
                                           Integer sourcePageNumber, int ordem,
                                           List<AlternativePublicationData> alternatives,
                                           List<ImagePublicationData> images, String topic, SharedText sharedText, UUID draftQuestionId) {
    }

    public record AlternativePublicationData(char label, String text, int ordem) {
    }

    public record ImagePublicationData(String storageKey, String contentType, int ordem, Character alternativeLabel) {
    }
}
