package com.dat.dateca.exam.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco.Mudanca;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Corrige o segmento de uma prova importada. Links, tentativas, notas e ranking não mudam. */
@Service
@RequiredArgsConstructor
public class SegmentoDaProva {
    private final AcervoExames acervo;
    private final SegmentosDoBanco segmentos;

    @Transactional
    public void mudar(UUID provaId, long segmento, long autor) {
        Prova prova = travar(provaId);
        if (!prova.isImportada()) throw new ProvaConflitoException("Só uma prova importada pertence a um segmento.");
        if (prova.getProximaVersaoId() != null) {
            throw new ProvaConflitoException("Esta versão já foi substituída. Mude o segmento na versão atual.");
        }
        if (prova.getSegmentoId() == segmento) return;
        segmentos.mudarProva(new Mudanca(prova.getTitulo(), prova.getQuestoes().size(), prova.getSegmentoId(), segmento), autor);
        prova.classificar(segmento);
        // As versões anteriores acompanham a atual.
        for (UUID id = prova.getVersaoAnteriorId(); id != null; ) {
            Prova anterior = travar(id);
            anterior.classificar(segmento);
            id = anterior.getVersaoAnteriorId();
        }
    }

    private Prova travar(UUID id) {
        return acervo.travarProva(id).orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada"));
    }
}
