package com.dat.dateca.shared.erro;

/** O item não existe ou não é visível para a conta. Respondida com 404. */
public class NaoEncontradoException extends RuntimeException {
    public NaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
