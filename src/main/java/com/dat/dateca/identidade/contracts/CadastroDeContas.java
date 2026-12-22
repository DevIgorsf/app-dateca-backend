package com.dat.dateca.identidade.contracts;

/** Contas criadas a partir de um perfil acadêmico ou de um convite. Todas as operações exigem transação em curso. */
public interface CadastroDeContas {
    /** Cria a conta de aluno, já ativa, e devolve seu identificador. */
    long criarAluno(String login, String senha);

    /** Cria a conta de professor com convite pendente e envia o link para o e-mail. Uma falha no envio desfaz o cadastro. */
    long convidarProfessor(String login, String email);

    /** Cria a conta de professor, já ativa, para quem aceitou um convite de instituição pelo link do e-mail. */
    long criarProfessor(String login, String senha);

    /** Cria a conta de gestor de instituição, já ativa. O login é o e-mail do convite. */
    long criarGestor(String login, String senha);

    /** Há conta com esse login, sem diferenciar maiúsculas. */
    boolean loginEmUso(String login);

    /** O e-mail mudou: se o convite ainda estiver pendente, o link enviado ao endereço anterior perde a validade. */
    void invalidarConvitePendente(long contaId);

    void trocarSenha(long contaId, String senha);
}
