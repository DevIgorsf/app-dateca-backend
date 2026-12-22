package com.dat.dateca.avaliacoes.application;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Aulas ao vivo e as respostas dadas nelas. */
public interface RegistroAoVivo {
    enum Fase { PERGUNTA, RESULTADO, ENCERRADA }

    /** @param questao posição na prova, a partir de 0 */
    record Aula(UUID id, UUID turma, UUID prova, long docente, int questao, Fase fase, LocalDateTime faseDesde,
                LocalDateTime criadaEm, LocalDateTime encerradaEm) {
    }

    /** @param alternativa letra original da questão */
    record Resposta(UUID aluno, UUID questao, char alternativa, boolean acertou, int pontos) {
    }

    /** @return falso se a turma já tem uma aula aberta */
    boolean abrir(Aula aula);

    /** Aula aberta da turma, bloqueada até o fim da transação. */
    Optional<Aula> travarAberta(UUID turma);

    Optional<Aula> aberta(UUID turma);

    Optional<Aula> aula(UUID id);

    /** Bloqueia a aula até o fim da transação: a resposta e a mudança de fase não se cruzam. */
    Optional<Aula> travar(UUID id);

    /** A aula mais recente das turmas, aberta ou encerrada depois de {@code desde}. */
    Optional<Aula> recente(Collection<UUID> turmas, LocalDateTime desde);

    /** Muda a questão e a fase. Na fase ENCERRADA, grava também o encerramento. */
    void avancar(UUID aula, int questao, Fase fase, LocalDateTime desde);

    /** @return falso se o aluno já respondeu a questão nesta aula */
    boolean responder(UUID aula, Resposta resposta, LocalDateTime em);

    List<Resposta> respostas(UUID aula);
}
