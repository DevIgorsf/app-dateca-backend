package com.dat.dateca.domain.prova;

import com.dat.dateca.shared.storage.FileStoragePort;

import java.util.Base64;
import java.util.List;
import java.util.UUID;

public record ProvaQuestaoAlunoDTO(
        UUID id,
        String statement,
        String alternativeA,
        String alternativeB,
        String alternativeC,
        String alternativeD,
        String alternativeE,
        List<String> imagens,
        int ordem
) {
    /** Sem o gabarito; as imagens da questão de origem vão embutidas em data URL. */
    public static ProvaQuestaoAlunoDTO de(ProvaQuestao questao, FileStoragePort storage) {
        List<String> imagens = questao.getOrigem() == null ? List.of() : questao.getOrigem().getImages().stream()
                .map(i -> "data:" + i.getContentType() + ";base64,"
                        + Base64.getEncoder().encodeToString(storage.load(i.getStorageKey())))
                .toList();
        return new ProvaQuestaoAlunoDTO(questao, imagens);
    }

    public ProvaQuestaoAlunoDTO(ProvaQuestao questao, List<String> imagens) {
        this(
                questao.getId(),
                questao.getStatement(),
                questao.getAlternativeA(),
                questao.getAlternativeB(),
                questao.getAlternativeC(),
                questao.getAlternativeD(),
                questao.getAlternativeE(),
                imagens, questao.getOrdem()
        );
    }
}
