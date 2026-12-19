package com.dat.dateca.domain.prova;

import com.dat.dateca.shared.SharedText;
import com.dat.dateca.shared.storage.FileStoragePort;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
        int ordem,
        Map<Character, List<String>> imagensAlternativas,
        SharedText sharedText
) {
    /** Sem o gabarito; as imagens da questão de origem vão embutidas em data URL. */
    public static ProvaQuestaoAlunoDTO de(ProvaQuestao questao, FileStoragePort storage) {
        return de(questao, storage, null);
    }

    static ProvaQuestaoAlunoDTO de(ProvaQuestao questao, FileStoragePort storage, UUID aluno) {
        var ordem = OrdemAlternativas.de(questao, aluno);
        var imagens = new ArrayList<String>();
        var alternativas = new LinkedHashMap<Character, List<String>>();
        if (questao.getOrigem() == null) {
            questao.getImagens().forEach(bytes -> imagens.add("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes)));
        } else {
            for (var image : questao.getOrigem().getImages()) {
                String url = "data:" + image.getContentType() + ";base64,"
                        + Base64.getEncoder().encodeToString(storage.load(image.getStorageKey()));
                Character letra = ordem.exibida(image.getAlternativeLabel());
                if (letra == null) imagens.add(url);
                else alternativas.computeIfAbsent(letra, k -> new ArrayList<>()).add(url);
            }
        }
        return new ProvaQuestaoAlunoDTO(questao.getId(), questao.getStatement(),
                ordem.texto(questao, 'A'), ordem.texto(questao, 'B'), ordem.texto(questao, 'C'),
                ordem.texto(questao, 'D'), ordem.texto(questao, 'E'), imagens, questao.getOrdem(), alternativas,
                questao.getOrigem() == null ? null : questao.getOrigem().getSharedText());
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
                imagens, questao.getOrdem(), Map.of(),
                questao.getOrigem() == null ? null : questao.getOrigem().getSharedText()
        );
    }
}
