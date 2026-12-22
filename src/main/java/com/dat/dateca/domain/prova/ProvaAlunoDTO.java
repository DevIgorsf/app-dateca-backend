package com.dat.dateca.domain.prova;

import com.dat.dateca.shared.storage.FileStoragePort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Prova para o aluno responder.
 *
 * <p>Numa prova com duração ainda não iniciada, {@code tentativa} é nula e {@code questoes} vem vazia: as questões
 * só aparecem depois de {@code POST /prova/{id}/iniciar}, que começa a contar o tempo.
 */
public record ProvaAlunoDTO(
        UUID id,
        String titulo,
        String descricao,
        String disciplina,
        String dificuldade,
        String capaUrl,
        List<ProvaQuestaoAlunoDTO> questoes,
        int totalQuestoes,
        Integer duracaoMinutos,
        boolean gabaritoAoFinal,
        LocalDateTime gabaritoLiberadoEm,
        ProvaTentativaDTO tentativa,
        boolean deAluno,
        boolean desafio
) {
    public ProvaAlunoDTO(Prova prova, FileStoragePort storage) {
        this(prova, storage, null, null);
    }

    public ProvaAlunoDTO(Prova prova, FileStoragePort storage, ProvaTentativaDTO tentativa, UUID aluno) {
        this(
                prova.getId(),
                prova.tituloComVersao(),
                prova.getDescricao(),
                prova.getDisciplina(),
                prova.getDificuldade().getDescription(),
                prova.getCapaUrl(),
                prova.getQuestoes().stream().map(q -> ProvaQuestaoAlunoDTO.de(q, storage, aluno)).toList(),
                prova.getQuestoes().size(),
                prova.getDuracaoMinutos(),
                prova.isGabaritoAoFinal(),
                prova.getGabaritoLiberadoEm(),
                tentativa,
                prova.isDeAluno(),
                prova.isDesafio()
        );
    }

    /** Capa de uma prova com duração ainda não iniciada: sem as questões. */
    public static ProvaAlunoDTO naoIniciada(Prova prova) {
        return new ProvaAlunoDTO(prova.getId(), prova.tituloComVersao(), prova.getDescricao(), prova.getDisciplina(),
                prova.getDificuldade().getDescription(), prova.getCapaUrl(), List.of(), prova.getQuestoes().size(),
                prova.getDuracaoMinutos(), prova.isGabaritoAoFinal(), prova.getGabaritoLiberadoEm(), null,
                prova.isDeAluno(), prova.isDesafio());
    }
}
