package com.dat.dateca.avisos.contracts;

import com.dat.dateca.identidade.contracts.Papel;

import java.util.Collection;
import java.util.UUID;

/**
 * Entrega de avisos com conteúdo e destinatários prontos. Quem silenciou a categoria não recebe; a mesma chave não é
 * entregue duas vezes na mesma caixa. Grava na transação de quem chama: um rollback desfaz o aviso.
 */
public interface EnvioAvisos {
    /** @return quantos alunos ainda não tinham este aviso */
    int enviar(Collection<UUID> alunos, Aviso aviso);

    /** Envia a todos os alunos cadastrados, menos {@code exceto}. */
    int enviarATodos(UUID exceto, Aviso aviso);

    /** Envia às contas do painel (professor, gestor ou administração). */
    int enviarAsContas(Collection<Long> contas, Aviso aviso);

    /** Envia a todas as contas do papel, como a administração inteira. */
    int enviarAoPapel(Papel papel, Aviso aviso);
}
