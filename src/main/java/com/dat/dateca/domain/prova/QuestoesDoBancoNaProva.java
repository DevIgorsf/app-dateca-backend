package com.dat.dateca.domain.prova;

import com.dat.dateca.domain.simulado.BancoDeTreino;
import com.dat.dateca.questoes.contracts.Classificacoes;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Questões do banco oficial escolhidas por um aluno para a prova dele. O servidor copia o conteúdo e o gabarito
 * atuais: o aluno escolhe a questão, mas não informa o que ela contém.
 */
record QuestoesDoBancoNaProva(BancoDeTreino banco, SegmentosDoBanco segmentos, ProvaQuestaoRepository questoes,
                              CorrecoesPublicadas correcoes, Classificacoes classificacoes, Clock clock) {
    /**
     * Preenche as questões do banco com o conteúdo atual. Recusa as que estão fora do banco liberado, as repetidas e
     * as de provas que o autor ainda vai fazer, cujo gabarito ele veria na montagem.
     */
    List<ProvaQuestaoForm> preencher(List<ProvaQuestaoForm> pedidas, UUID autor) {
        if (pedidas == null || pedidas.stream().allMatch(q -> q.bancoId() == null)) {
            return pedidas == null ? List.of() : pedidas;
        }
        Map<UUID, BancoDeTreino.Questao> liberadas = banco.questoes(segmentos.liberados()).stream()
                .collect(Collectors.toMap(BancoDeTreino.Questao::id, Function.identity(), (a, b) -> a));
        var protegidas = banco.protegidas(autor, LocalDateTime.now(clock));
        var ids = pedidas.stream().map(ProvaQuestaoForm::bancoId).filter(id -> id != null).toList();
        Map<UUID, ProvaQuestao> originais = questoes.findAllById(ids).stream()
                .collect(Collectors.toMap(ProvaQuestao::getId, Function.identity()));
        var chaves = new HashSet<UUID>();
        List<ProvaQuestaoForm> preenchidas = new ArrayList<>();
        for (int n = 0; n < pedidas.size(); n++) {
            var pedida = pedidas.get(n);
            if (pedida.bancoId() == null) {
                preenchidas.add(pedida);
                continue;
            }
            var liberada = liberadas.get(pedida.bancoId());
            var original = originais.get(pedida.bancoId());
            if (liberada == null || original == null || protegidas.contains(liberada.chave())) {
                throw new ProvaInvalidaException("Questão " + (n + 1) + ": não está mais disponível no banco. Remova e escolha outra.");
            }
            if (!chaves.add(liberada.chave())) {
                throw new ProvaInvalidaException("Questão " + (n + 1) + ": já está nesta prova.");
            }
            var atual = correcoes.paraCopia(original);
            preenchidas.add(new ProvaQuestaoForm(atual.texto(), original.getAlternativeA(), original.getAlternativeB(),
                    original.getAlternativeC(), original.getAlternativeD(), original.getAlternativeE(),
                    atual.correta(), original.getComment(), original.getId()));
        }
        return preenchidas;
    }

    /** Liga as cópias à origem e às imagens. Chame depois de criar as questões da prova. */
    void vincular(Prova prova) {
        var ids = prova.getQuestoes().stream().map(ProvaQuestao::getBancoQuestaoId).filter(id -> id != null).toList();
        if (ids.isEmpty()) return;
        Map<UUID, ProvaQuestao> originais = questoes.findAllById(ids).stream()
                .collect(Collectors.toMap(ProvaQuestao::getId, Function.identity()));
        for (var copia : prova.getQuestoes()) {
            var original = copia.getBancoQuestaoId() == null ? null : originais.get(copia.getBancoQuestaoId());
            if (original == null) continue;
            copia.vincularOrigem(original.getOrigem());
            copia.getImagens().addAll(original.getImagens());
        }
    }

    /** Copia a classificação para os filtros e o desempenho. Chame depois de gravar a prova. */
    void classificar(Prova prova) {
        for (var copia : prova.getQuestoes()) {
            if (copia.getBancoQuestaoId() != null) {
                classificacoes.copiar(copia.getBancoQuestaoId().toString(), copia.getId());
            }
        }
    }
}
