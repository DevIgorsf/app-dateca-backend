package com.dat.dateca.domain.question;

import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CorrecaoBanco {
    private final JdbcTemplate db;
    public record Conteudo(String texto, Character correta) {}

    public Conteudo paraCopia(ProvaQuestao q) {
        var dados = db.queryForMap("""
                select (select enunciado from revisao_publicada where questao=? and tipo='TEXTO' order by id desc limit 1) texto,
                       (select alternativa from revisao_publicada where questao=? and tipo in ('FUTURA','GABARITO','ANULAR')
                        order by id desc limit 1) letra
                """, q.getId().toString(),q.getId().toString());
        String letra=(String)dados.get("letra");
        if (letra==null && q.isAnulada()) throw new ProvaInvalidaException("Substitua a questão anulada antes de reutilizá-la.");
        return new Conteudo(dados.get("texto")==null?q.getStatement():(String)dados.get("texto"),
                letra==null?q.getCorrectAnswer():letra.charAt(0));
    }
}
