package com.dat.dateca.identidade.contracts;

import java.util.Optional;

/**
 * Necessidade da Identidade, implementada pelo módulo que guarda o endereço de contato.
 * Permite enviar a recuperação de senha sem que a Identidade conheça o perfil acadêmico.
 */
public interface DestinosDeRecuperacao {
    /** E-mail cadastrado no perfil de aluno vinculado à conta com este login, se houver. */
    Optional<String> emailDoAluno(String login);
}
