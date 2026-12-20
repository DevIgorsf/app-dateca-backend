package com.dat.dateca.academico.contracts;

/**
 * Perfil acadêmico vinculado a uma conta por usuario_id. Matrícula e e-mail são nulos quando não há perfil
 * do tipo pedido. Exclusivo é falso quando a conta também está vinculada a um perfil do outro tipo.
 */
public record VinculoConta(String matricula, String email, boolean exclusivo) {
    @Override
    public String toString() {
        return "VinculoConta[exclusivo=" + exclusivo + "]";
    }
}
