package com.dat.dateca.suporte.domain;

import com.dat.dateca.academico.contracts.PerfilAcademico;
import com.dat.dateca.academico.contracts.VinculoConta;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.SituacaoAcesso;

/** Regras do atendimento de contas que não dependem de banco, transporte ou relógio. */
public final class Atendimento {
    public static final int MOTIVO_MINIMO = 5;

    private Atendimento() {}

    /** Primeira letra e domínio. Devolve nulo para endereço ausente ou malformado. */
    public static String mascarar(String email) {
        if (email == null || !email.matches("[^@\\s]+@[^@\\s]+")) return null;
        return email.charAt(0) + "***@" + email.substring(email.indexOf('@') + 1);
    }

    public static String estado(SituacaoAcesso conta) {
        return (conta.bloqueada() ? "Bloqueada" : conta.convitePendente() ? "Convite pendente" : "Ativa")
                + " · acesso " + conta.revisao();
    }

    public static String motivo(String informado) {
        String motivo = informado == null ? "" : informado.strip();
        if (motivo.length() < MOTIVO_MINIMO)
            throw new ConflitoAtendimento("Descreva o motivo em pelo menos " + MOTIVO_MINIMO + " caracteres.");
        return motivo;
    }

    /** Perfil acadêmico que deve existir para cada papel atendido. ADMIN não é atendido. */
    public static PerfilAcademico perfil(Papel papel) {
        return switch (papel) {
            case STUDENT -> PerfilAcademico.ALUNO;
            case PROFESSOR -> PerfilAcademico.PROFESSOR;
            case ADMIN -> throw new IllegalArgumentException("Conta administrativa não é atendida pelo suporte.");
            case GESTOR -> throw new IllegalArgumentException("Conta de gestor é atendida na ficha da instituição.");
        };
    }

    /** O vínculo é consistente quando só há perfil do papel da conta e a matrícula coincide com o login. */
    public static boolean vinculoConsistente(SituacaoAcesso conta, VinculoConta vinculo) {
        return vinculo.exclusivo() && vinculo.matricula() != null && vinculo.matricula().equals(conta.login());
    }

    /** Ação pedida sobre a revisão exibida na ficha. */
    public static void conferir(SituacaoAcesso conta, VinculoConta vinculo, long revisaoExibida) {
        if (!vinculoConsistente(conta, vinculo) || conta.revisao() != revisaoExibida)
            throw new ConflitoAtendimento("Confira o vínculo e atualize a ficha antes de continuar.");
    }
}
