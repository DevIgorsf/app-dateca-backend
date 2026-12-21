package com.dat.dateca.questoes.infrastructure;

import java.util.Collection;
import com.dat.dateca.domain.question.BancoEditorialService;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.BancoReutilizavel;
import com.dat.dateca.questoes.contracts.ImagemDeQuestao;
import com.dat.dateca.questoes.contracts.QuestaoAvulsa;
import com.dat.dateca.questoes.contracts.QuestaoReutilizavel;
import com.dat.dateca.questoes.contracts.QuestoesAvulsas;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class BancoReutilizavelEditorial implements BancoReutilizavel {
    private final BancoEditorialService editorial;
    private final QuestoesAvulsas avulsas;
    private final QuestoesDeProva deProvas;
    private final JdbcTemplate db;

    @Override
    public void autorizar(ContaAutenticada conta, Collection<String> questoes) {
        editorial.autorizar(conta, questoes);
    }

    @Override
    @Transactional(readOnly = true)
    public QuestaoReutilizavel obter(String questao) {
        var copia = questao.matches("[0-9]+") ? avulsa(Long.valueOf(questao))
                : deProvas.paraReuso(UUID.fromString(questao)).orElseThrow(EntityNotFoundException::new);
        return db.queryForList("select assunto from tax_ficha where questao=? and assunto<>''", String.class, questao)
                .stream().findFirst().map(copia::comTopico).orElse(copia);
    }

    private QuestaoReutilizavel avulsa(Long id) {
        QuestaoAvulsa q = avulsas.porId(List.of(id)).get(id);
        if (q == null) throw new EntityNotFoundException();
        List<QuestaoReutilizavel.Alternativa> alternativas = new ArrayList<>();
        for (int i = 0; i < q.alternativas().size(); i++) {
            String texto = q.alternativas().get(i);
            if (texto != null && !texto.isBlank()) {
                alternativas.add(new QuestaoReutilizavel.Alternativa((char) ('A' + i), texto));
            }
        }
        return new QuestaoReutilizavel(q.enunciado(), null, q.gabarito(), alternativas,
                q.imagens().stream().map(ImagemDeQuestao::embutida).toList(), null);
    }
}
