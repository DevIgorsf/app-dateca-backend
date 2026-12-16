package com.dat.dateca.domain.gamificacao;

import java.util.List;

/**
 * Painel de progresso do aluno.
 *
 * @param novasConquistas desbloqueadas nesta consulta, para o aviso de "conquista nova"
 */
public record ProgressoDTO(SequenciaEstudo sequencia, MetaSemanalDTO meta, long conquistasDesbloqueadas,
                           int conquistasTotal, List<ConquistaDTO> novasConquistas) {
}
