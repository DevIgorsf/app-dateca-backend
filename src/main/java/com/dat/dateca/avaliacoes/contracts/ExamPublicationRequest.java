package com.dat.dateca.avaliacoes.contracts;

import java.util.List;
import java.util.UUID;

/**
 * @param segmentoId segmento de uma prova nova. A nova versão de uma prova fica no segmento da anterior.
 * @param soDoAutor  a prova nova não é oferecida a nenhum aluno. O autor usa as questões em outras provas
 */
public record ExamPublicationRequest(UUID sourceImportJobId, String title, String institution, Integer year,
                                      String edition, String subjectArea, Long publishedByUserId, boolean paraAlunos,
                                      List<QuestionPublicationData> questions, long segmentoId, boolean soDoAutor) {

    public record QuestionPublicationData(int number, String statement, Character correctAlternativeLabel, boolean annulled,
                                           Integer sourcePageNumber, int ordem,
                                           List<AlternativePublicationData> alternatives,
                                           List<ImagePublicationData> images, String topic, TextoBase sharedText, UUID draftQuestionId) {
    }

    public record AlternativePublicationData(char label, String text, int ordem) {
    }

    public record ImagePublicationData(String storageKey, String contentType, int ordem, Character alternativeLabel) {
    }
}
