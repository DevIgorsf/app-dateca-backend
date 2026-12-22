package com.dat.dateca.instituicoes.contracts;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/** A vaga que uma conta ocupa numa instituição, para o módulo Acesso calcular os direitos dela. */
public interface VagasInstitucionais {
    enum Tipo { PROFESSOR, ALUNO }

    /**
     * Participação de professor ou aluno. {@code fim} é o instante, exclusivo, em que o contrato vigente termina, e
     * {@code segmentos} são os dele. Sem contrato vigente, {@code fim} é nulo e {@code segmentos} fica vazio.
     */
    record Vaga(long conta, long instituicao, String nome, Tipo tipo, Instant fim, Set<Long> segmentos) {
        public Vaga {
            segmentos = segmentos == null ? Set.of() : Set.copyOf(segmentos);
        }

        public boolean vigente(Instant agora) {
            return fim != null && agora.isBefore(fim);
        }
    }

    /** Vazio quando a conta não participa de instituição ou participa como gestor, que não ocupa vaga. */
    Optional<Vaga> daConta(long conta, Instant agora);
}
