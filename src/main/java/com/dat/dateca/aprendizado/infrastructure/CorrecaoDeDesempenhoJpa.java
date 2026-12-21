package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.avaliacoes.contracts.CorrecaoDeDesempenho;
import com.dat.dateca.domain.caderno.CadernoService;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class CorrecaoDeDesempenhoJpa implements CorrecaoDeDesempenho {
    private final DesempenhoQuestaoRepository desempenho;
    private final CadernoService caderno;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean corrigir(UUID submissao, UUID questao, boolean acertou, LocalDate visivelAPartir) {
        var linha = desempenho.findByFonteAndReferenciaId(FonteDesempenho.PROVA, submissao).stream()
                .filter(l -> l.getProvaQuestaoId().equals(questao)).findFirst();
        linha.ifPresent(l -> caderno.corrigirEntrega(l, visivelAPartir, acertou));
        return linha.isPresent();
    }
}
