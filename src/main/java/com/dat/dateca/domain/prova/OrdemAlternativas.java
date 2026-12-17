package com.dat.dateca.domain.prova;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Letras originais nas posições que o aluno vê. O rascunho usa as posições exibidas,
 * a submissão e os relatórios usam as letras originais. */
record OrdemAlternativas(List<Character> letras) {
    static OrdemAlternativas de(ProvaQuestao questao, UUID aluno) {
        if (aluno == null || !Boolean.TRUE.equals(questao.getProva().getEmbaralharAlternativas())) {
            return new OrdemAlternativas(List.of('A', 'B', 'C', 'D', 'E'));
        }
        var ordem = new ArrayList<Character>();
        for (char letra = 'A'; letra <= 'E'; letra++) {
            if (questao.possuiAlternativa(letra)) ordem.add(letra);
        }
        // A mesma questão na mesma tentativa precisa manter a ordem depois de recarregar a página.
        var chave = UUID.nameUUIDFromBytes((aluno + ":" + questao.getId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Collections.shuffle(ordem, new Random(chave.getLeastSignificantBits()));
        return new OrdemAlternativas(ordem);
    }

    Character original(Character exibida) {
        if (exibida == null) return null;
        int i = Character.toUpperCase(exibida) - 'A';
        return i >= 0 && i < letras.size() ? letras.get(i) : null;
    }

    Character exibida(Character original) {
        if (original == null) return null;
        int i = letras.indexOf(Character.toUpperCase(original));
        return i < 0 ? null : (char) ('A' + i);
    }

    String texto(ProvaQuestao q, char exibida) {
        Character letra = original(exibida);
        return letra == null ? null : q.alternativa(letra);
    }
}
