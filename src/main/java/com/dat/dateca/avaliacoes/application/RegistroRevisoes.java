package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.ProvaSubmissao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistência dos relatos em análise e das decisões publicadas. */
public interface RegistroRevisoes {
    record Relato(UUID questao, int rodada, String estado, String turma) {
        boolean aberto() {
            return estado.equals("ABERTA") || estado.equals("EM_ANALISE");
        }
    }

    record Decisao(long relato, UUID prova, String titulo, long aprovador, Character anterior,
                   RevisaoAplicacao.Previa previa) {
    }

    /** Prova da questão relatada. Vazio se o relato não existir ou se referir a uma questão avulsa. */
    Optional<UUID> provaDoRelato(long relato);

    /** Bloqueia o relato até o fim da transação em curso. */
    Relato travar(long relato, UUID prova);

    long ultimaRevisao(UUID prova);

    boolean publicada(long relato, int rodada);

    /** Grava a decisão, conclui o relato e devolve o identificador da revisão. */
    long publicar(Decisao decisao);

    void registrarNota(long revisao, UUID submissao, UUID aluno, int antes, int depois);

    Optional<UUID> alunoDoRelato(long relato);

    List<ProvaSubmissao> entregas(UUID prova);

    /** Decisões das provas publicadas pela conta, ou de todas se {@code todas}. */
    List<RevisaoAplicacao.DecisaoDocente> decisoes(boolean todas, long conta);

    List<RevisaoAplicacao.Historico> doAluno(UUID aluno, long conta);
}
