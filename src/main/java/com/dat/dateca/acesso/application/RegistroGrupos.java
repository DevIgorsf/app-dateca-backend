package com.dat.dateca.acesso.application;

import com.dat.dateca.acesso.domain.Grupo;

import java.util.Optional;

/** Grupos dos planos em grupo. O grupo é identificado pelo titular. */
public interface RegistroGrupos {
    Optional<Grupo> grupo(long titular);

    /** Lê o grupo e o reserva até o fim da transação. */
    Optional<Grupo> reservar(long titular);

    Optional<Grupo> reservarPeloCodigo(String codigo);

    /** Titular do grupo de que a conta é membro. */
    Optional<Long> titularDe(long membro);

    /** @return falso se o código já é de outro grupo */
    boolean criar(long titular, String codigo);

    /** @return falso se o código já é de outro grupo */
    boolean trocarCodigo(long titular, String codigo);

    /** Grava a entrada de quem está em {@code grupo} e não estava. */
    void salvarMembros(Grupo grupo);

    void excluir(long titular);
}
