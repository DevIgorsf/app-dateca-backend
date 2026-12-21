package com.dat.dateca.domain.simulado;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Banco oficial para treino. A chave identifica a mesma questão em todas as versões e cópias dela. */
public interface BancoDeTreino {
    record Questao(UUID id, UUID chave, String banca, Integer ano) {
    }

    /** Questões com gabarito das versões atuais, nos segmentos informados. */
    List<Questao> questoes(Collection<Long> segmentos);

    Map<UUID, UUID> chaves(Collection<UUID> questoes);

    /**
     * Chaves das questões que ainda não podem ser reveladas ao aluno:
     * <ul>
     * <li>provas oficiais agendadas, com tempo ou em modo prova;</li>
     * <li>provas para as quais uma turma o convocou;</li>
     * <li>provas com tempo ou em modo prova que ele já começou.</li>
     * </ul>
     * A proteção acaba quando a prova encerra ou, fora do modo prova, quando ele a entrega.
     */
    Set<UUID> protegidas(UUID aluno, LocalDateTime agora);
}
