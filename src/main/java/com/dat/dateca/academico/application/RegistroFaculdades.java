package com.dat.dateca.academico.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Catálogo de faculdades e a escolha de cada aluno, gravados no banco. */
public interface RegistroFaculdades {
    enum Situacao { ATIVA, SUGERIDA }

    record Faculdade(long id, String nome, String sigla, String cidade, String uf, Situacao situacao,
                     Instant criadaEm) {
    }

    record Dados(String nome, String sigla, String cidade, String uf) {
    }

    record ComAlunos(Faculdade faculdade, long alunos) {
    }

    /** Ativas cujo nome, sigla ou cidade contém o texto, em ordem de nome. Sem texto, as primeiras. */
    List<Faculdade> buscarAtivas(String texto, int limite);

    /** Todas, ou só as da situação, com quantos alunos escolheram cada uma. Sugeridas mais antigas primeiro. */
    List<ComAlunos> listar(Situacao situacao);

    List<Faculdade> ativas();

    Optional<Faculdade> porId(long id);

    /** Comparação do banco: sem diferenciar maiúsculas nem acentos. */
    Optional<Faculdade> porNome(String nome);

    Optional<Faculdade> travar(long id);

    long criar(Dados dados, Situacao situacao, UUID sugeridaPor, Instant em);

    void editar(long id, Dados dados);

    void aprovar(long id);

    void excluir(long id);

    long alunos(long faculdade);

    /** @return quantos alunos mudaram */
    int moverAlunos(long de, long para);

    Optional<Long> doAluno(UUID aluno);

    /** Nulo apaga a escolha. */
    void escolher(UUID aluno, Long faculdade);

    Map<UUID, Long> alunosDasAtivas();
}
