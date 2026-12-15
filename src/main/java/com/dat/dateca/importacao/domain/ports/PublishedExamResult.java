package com.dat.dateca.importacao.domain.ports;

import java.util.UUID;

public record PublishedExamResult(UUID examId, UUID provaId) {
    public PublishedExamResult(UUID examId) {
        this(examId, null);
    }
}
