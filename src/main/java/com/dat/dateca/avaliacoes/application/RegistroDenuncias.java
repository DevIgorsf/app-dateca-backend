package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.domain.prova.Prova;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Denúncias de provas de alunos e as provas a que se referem. */
public interface RegistroDenuncias {
    enum Situacao { PENDENTE, ACEITA, ARQUIVADA }

    record Denuncia(UUID prova, UUID aluno, DenunciasDeProvas.Motivo motivo, String detalhe, LocalDateTime criadaEm,
                    Situacao situacao) {
    }

    /** @return falso se o aluno já tinha denunciado a prova */
    boolean registrar(Denuncia denuncia);

    /** Da mais recente para a mais antiga. */
    List<Denuncia> todas();

    /** @return quantas pendentes mudaram */
    int resolverPendentes(UUID prova, Situacao situacao, long admin, LocalDateTime agora);

    Optional<Prova> prova(UUID id);

    Optional<Prova> travarProva(UUID id);

    List<Prova> provas(Collection<UUID> ids);

    long participantes(UUID prova);
}
