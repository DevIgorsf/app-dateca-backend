package com.dat.dateca.questoes.contracts;

import java.util.Optional;

/** Relatos de alunos sobre questões. Questões guarda o relato. Quem aplicou a questão decide e pede a conclusão. */
public interface RelatosDeQuestao {
    record Relato(long id, String questao, int rodada, String estado, long autor, String descricao) {
        @Override
        public String toString() {
            return "Relato[id=" + id + ", questao=" + questao + ", rodada=" + rodada + ", estado=" + estado + "]";
        }
    }

    Optional<Relato> relato(long id);

    /** Bloqueia o relato até o fim da transação de quem chama. */
    Relato travar(long id);

    /** Conclui o relato na transação de quem chama. */
    void concluir(long id, boolean descartado, String parecer);
}
