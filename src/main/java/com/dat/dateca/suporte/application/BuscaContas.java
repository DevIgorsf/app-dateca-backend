package com.dat.dateca.suporte.application;

import com.dat.dateca.identidade.contracts.Papel;

import java.util.List;
import java.util.Optional;

/**
 * Projeção temporária de leitura sobre usuarios, student e professors para a tela Contas e suporte.
 * Retirar na AR6, quando Acadêmico publicar a busca de vínculos.
 */
public interface BuscaContas {
    int POR_PAGINA = 20;

    /** Até POR_PAGINA + 1 contas, para o cliente saber se há próxima página. */
    List<FichaConta.Conta> buscar(String termo, Papel perfil, FichaConta.Situacao situacao, int pagina);

    Optional<FichaConta.Conta> porId(long id);
}
