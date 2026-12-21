package com.dat.dateca.academico.contracts;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PerfisDeAlunos {
    record Ordem(String campo, boolean crescente) {
    }

    record Pagina(List<PerfilAluno> alunos, long total) {
    }

    Optional<PerfilAluno> perfil(UUID aluno);

    /** Aluno vinculado à conta por usuario_id, qualquer que seja o papel atual dela. */
    Optional<UUID> alunoVinculado(long conta);

    /** Perfis existentes entre os pedidos, em ordem de nome. */
    List<PerfilAluno> perfis(Collection<UUID> alunos);

    default Map<UUID, String> nomes(Collection<UUID> alunos) {
        Map<UUID, String> nomes = new HashMap<>();
        perfis(alunos).forEach(p -> nomes.put(p.id(), p.nome()));
        return nomes;
    }

    /** Para citar o aluno num aviso a um amigo. */
    default String primeiroNome(UUID aluno) {
        return perfil(aluno).map(p -> p.nome().split(" ")[0]).orElse("Um amigo");
    }

    /** Alunos cujo nome ou matrícula contém o texto. */
    Pagina buscar(String texto, int pagina, int tamanho, List<Ordem> ordem);
}
