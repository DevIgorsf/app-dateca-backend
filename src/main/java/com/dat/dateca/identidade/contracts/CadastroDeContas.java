package com.dat.dateca.identidade.contracts;

/** Contas criadas a partir de um perfil acadêmico. Todas as operações exigem transação em curso. */
public interface CadastroDeContas {
    /** Cria a conta de aluno, já ativa, e devolve seu identificador. */
    long criarAluno(String login, String senha);

    /** Cria a conta de professor com convite pendente e envia o link para o e-mail. Uma falha no envio desfaz o cadastro. */
    long convidarProfessor(String login, String email);

    /** O e-mail mudou: se o convite ainda estiver pendente, o link enviado ao endereço anterior perde a validade. */
    void invalidarConvitePendente(long contaId);

    void trocarSenha(long contaId, String senha);
}
