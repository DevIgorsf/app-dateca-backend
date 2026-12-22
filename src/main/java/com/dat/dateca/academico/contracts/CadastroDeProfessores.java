package com.dat.dateca.academico.contracts;

/** Professor que cria a própria conta pelo link de um convite de instituição. Exige transação em curso. */
public interface CadastroDeProfessores {
    /**
     * Cria o perfil e a conta, já ativa, com a matrícula como login.
     *
     * @throws MatriculaEmUso se já houver conta com essa matrícula
     */
    long cadastrar(long matricula, String nome, String telefone, String email, String senha);

    class MatriculaEmUso extends RuntimeException {
        public MatriculaEmUso() {
            super("Já existe uma conta com essa matrícula. Entre com ela para aceitar o convite.");
        }
    }
}
