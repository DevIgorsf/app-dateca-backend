package com.dat.dateca.gamificacao.application;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Duelos ao vivo gravados no banco: convite, aceite, questões sorteadas e respostas. */
public interface RegistroDuelos {
    enum Situacao { CONVIDADO, ACEITO, RECUSADO, CANCELADO }

    /** @param fim quando terminou ou deixou de valer; nulo enquanto pode estar aberto */
    record Duelo(UUID id, UUID desafiante, UUID desafiado, int questoes, Situacao situacao, LocalDateTime criadoEm,
                 LocalDateTime conviteAte, LocalDateTime inicio, LocalDateTime fim) {
        public boolean participa(UUID aluno) {
            return desafiante.equals(aluno) || desafiado.equals(aluno);
        }

        public UUID oponente(UUID aluno) {
            return desafiante.equals(aluno) ? desafiado : desafiante;
        }
    }

    /** @param ordem posição da questão, a partir de 0 */
    record Resposta(UUID aluno, int ordem, char alternativa, boolean acertou, int pontos, LocalDateTime em) {
    }

    /** Pontos de cada lado num duelo terminado entre os dois. */
    record Confronto(int pontosDoPrimeiro, int pontosDoSegundo) {
    }

    void criar(Duelo duelo, List<UUID> questoes);

    Optional<Duelo> travar(UUID id);

    /**
     * Marca os alunos como ocupados com o duelo. Cada aluno tem um duelo aberto por vez, então dois convites ao mesmo
     * tempo não passam juntos.
     *
     * @return falso se algum deles já está em outro duelo
     */
    boolean reservar(UUID duelo, Collection<UUID> alunos);

    /** Convidados ou aceitos ainda sem {@code fim}, do mais novo ao mais antigo. */
    List<Duelo> semFim(UUID aluno);

    /** O mais novo que terminou depois de {@code desde}. */
    Optional<Duelo> terminadoDesde(UUID aluno, LocalDateTime desde);

    void aceitar(UUID id, LocalDateTime inicio);

    /** Grava o fim e libera os dois alunos para outro duelo. */
    void terminar(UUID id, Situacao situacao, LocalDateTime fim);

    List<UUID> questoes(UUID duelo);

    List<Resposta> respostas(UUID duelo);

    /** @return falso se o aluno já respondeu esta questão */
    boolean responder(UUID duelo, Resposta resposta);

    /** Duelos aceitos e terminados entre os dois, com os pontos de {@code primeiro} e de {@code segundo}. */
    List<Confronto> confrontos(UUID primeiro, UUID segundo);
}
