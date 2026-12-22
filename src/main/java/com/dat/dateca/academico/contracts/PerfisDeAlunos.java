package com.dat.dateca.academico.contracts;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    /** Quem, entre os pedidos, escolheu não aparecer nos rankings vistos por outros alunos. */
    default Set<UUID> ocultosNoRanking(Collection<UUID> alunos) {
        Set<UUID> ocultos = new HashSet<>();
        perfis(alunos).stream().filter(PerfilAluno::rankingOculto).forEach(p -> ocultos.add(p.id()));
        return ocultos;
    }

    /** Os pedidos sem quem saiu do ranking, mantendo {@code atual}, que sempre vê a própria posição. */
    default List<UUID> visiveisNoRanking(Collection<UUID> alunos, UUID atual) {
        Set<UUID> ocultos = ocultosNoRanking(alunos);
        return alunos.stream().filter(a -> a.equals(atual) || !ocultos.contains(a)).toList();
    }

    /** Para citar o aluno num aviso a um amigo. */
    default String primeiroNome(UUID aluno) {
        return perfil(aluno).map(p -> p.nome().split(" ")[0]).orElse("Um amigo");
    }

    /** Alunos cujo nome ou matrícula contém o texto. */
    Pagina buscar(String texto, int pagina, int tamanho, List<Ordem> ordem);
}
