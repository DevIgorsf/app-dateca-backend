package com.dat.dateca.academico.contracts;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Porta que o módulo Instituições implementa para as turmas da instituição (M6, entrega I4). Acadêmico decide quem
 * cria, vê e entra numa turma; Instituições diz de qual instituição cada conta participa.
 */
public interface InstituicoesDasTurmas {
    /** {@code vigente} diz se o contrato da instituição está vigente agora. */
    record Vinculo(long instituicao, String nome, boolean vigente) {}

    /** Instituição em que a conta ocupa vaga de professor ou de aluno. */
    Optional<Vinculo> vaga(long conta);

    /** Instituição que a conta gere. */
    Optional<Vinculo> gestao(long conta);

    Map<Long, String> nomes(Collection<Long> instituicoes);

    /** Gestor que recebe o relatório semanal da instituição. */
    record Gestor(long instituicao, String nomeDaInstituicao, long conta, String nome, String email) {}

    /** Gestores com e-mail das instituições com contrato vigente agora. */
    List<Gestor> gestoresComContratoVigente();
}
