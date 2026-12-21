package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.application.RegistroAvisos;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RegistroAvisosJpa implements RegistroAvisos {
    private final ProvaRepository provas;
    private final ProvaSubmissaoRepository submissoes;
    private final EntityManager em;

    @Override
    public Optional<Prova> prova(UUID id) {
        return provas.findById(id);
    }

    @Override
    public List<Prova> publicadasComAbertura(LocalDate de, LocalDate ate) {
        return provas.findByPublicadaTrueAndDataAberturaBetween(de, ate);
    }

    @Override
    public boolean reivindicarAbertura(UUID prova, Instant agora) {
        return em.createNativeQuery(
                        "INSERT IGNORE INTO prova_abertura_notificada (prova_id, notificada_em) VALUES (?1, ?2)")
                .setParameter(1, prova)
                .setParameter(2, agora)
                .executeUpdate() > 0;
    }

    @Override
    public List<ProvaSubmissao> entregasPorAcertos(UUID prova) {
        return submissoes.findByProva_IdOrderByAcertosDescRespondidoEmAsc(prova);
    }
}
