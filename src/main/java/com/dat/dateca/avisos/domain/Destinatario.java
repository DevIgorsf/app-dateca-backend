package com.dat.dateca.avisos.domain;

import java.util.Objects;
import java.util.UUID;

/** Caixa de avisos: a do aluno, pelo perfil acadêmico, ou a da conta do painel. */
public sealed interface Destinatario {
    Categoria.Publico publico();

    record Aluno(UUID id) implements Destinatario {
        public Aluno {
            Objects.requireNonNull(id, "aluno");
        }

        @Override
        public Categoria.Publico publico() {
            return Categoria.Publico.ALUNO;
        }
    }

    record Conta(long id) implements Destinatario {
        @Override
        public Categoria.Publico publico() {
            return Categoria.Publico.PAINEL;
        }
    }
}
