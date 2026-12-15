package com.dat.dateca.domain.prova;

import java.util.Base64;
import com.dat.dateca.shared.storage.FileStoragePort;
import java.util.List;
import java.util.UUID;

public record ProvaAlunoDTO(
        UUID id,
        String titulo,
        String descricao,
        String disciplina,
        String dificuldade,
        String capaUrl,
        List<ProvaQuestaoAlunoDTO> questoes
) {
    public ProvaAlunoDTO(Prova prova, FileStoragePort storage) {
        this(
                prova.getId(),
                prova.getTitulo(),
                prova.getDescricao(),
                prova.getDisciplina(),
                prova.getDificuldade().getDescription(),
                prova.getCapaUrl(),
                prova.getQuestoes().stream().map(q -> new ProvaQuestaoAlunoDTO(q,
                        q.getOrigem() == null ? List.of() : q.getOrigem().getImages().stream()
                                .map(i -> "data:" + i.getContentType() + ";base64," +
                                        Base64.getEncoder().encodeToString(storage.load(i.getStorageKey())))
                                .toList())).toList()
        );
    }
}
