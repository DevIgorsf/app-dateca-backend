package com.dat.dateca.instituicoes.application;

import com.dat.dateca.instituicoes.domain.Convite;
import com.dat.dateca.instituicoes.domain.Membro;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Convites e participantes das instituições. As mudanças acontecem com a instituição reservada. */
public interface RegistroPessoas {
    Convite criar(long instituicao, PapelNaInstituicao papel, String email, String digest, Instant expiraEm, long autor);

    /** Convites da instituição, do mais novo ao mais antigo. */
    List<Convite> convites(long instituicao, int limite);

    Optional<Convite> convite(long id);

    Optional<Convite> conviteDoToken(String digest);

    /** Convites ainda pendentes para o e-mail, de qualquer instituição. O prazo é conferido por quem chama. */
    List<Convite> pendentesPara(String email, PapelNaInstituicao papel);

    /** Pendentes da instituição, para contar as vagas reservadas. */
    List<Convite> pendentes(long instituicao);

    void responder(long convite, Convite.Situacao situacao, Instant quando, Long conta);

    Membro entrar(Convite convite, long conta, String nome, Instant quando);

    List<Membro> membros(long instituicao);

    Optional<Membro> membro(long id);

    /** Participação atual da conta, em qualquer instituição. */
    Optional<Membro> participacao(long conta);

    /** Nome usado na última participação da conta, para o gestor que já tinha acesso. */
    Optional<String> ultimoNome(long conta);

    void sair(long membro, Membro.Saida saida, long autor, Instant quando);
}
