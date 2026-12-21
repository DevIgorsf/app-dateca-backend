package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.domain.simulado.BancoDeTreino;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.domain.prova.CorrecoesPublicadas;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.questoes.contracts.ImagemDeQuestao;
import com.dat.dateca.questoes.contracts.QuestaoDeProva;
import com.dat.dateca.questoes.contracts.QuestaoReutilizavel;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class QuestoesDeProvaJpa implements QuestoesDeProva {
    private final ProvaQuestaoRepository questoes;
    private final ProvaSubmissaoRepository submissoes;
    private final CorrecoesPublicadas correcoes;
    private final SegmentosDoBanco segmentos;
    private final BancoDeTreino banco;

    @Override
    public List<UUID> abertasAoQuiz(UUID aluno, LocalDateTime agora) {
        return semProtegidas(questoes.idsParaQuiz(agora.toLocalDate(), agora.toLocalTime(), segmentos.liberados()), aluno, agora);
    }

    private List<UUID> semProtegidas(List<UUID> ids, UUID aluno, LocalDateTime agora) {
        if (aluno == null) return ids;
        var protegidas = banco.protegidas(aluno, agora);
        if (protegidas.isEmpty()) return ids;
        var chaves = banco.chaves(ids);
        return ids.stream().filter(id -> !protegidas.contains(chaves.get(id))).toList();
    }

    @Override
    public Optional<QuestaoDeProva> abertaAoQuiz(UUID questao, UUID aluno, LocalDateTime agora) {
        if (semProtegidas(List.of(questao), aluno, agora).isEmpty()) return Optional.empty();
        return questoes.buscarParaQuiz(questao, agora.toLocalDate(), agora.toLocalTime(), segmentos.liberados()).map(q ->
                new QuestaoDeProva(q.getId(), q.getStatement(), Arrays.asList(q.getAlternativeA(), q.getAlternativeB(),
                        q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE()), q.getCorrectAnswer(),
                        q.getProva().getDificuldade(), q.getProva().getTitulo(), numeroNaProva(q)));
    }

    /** Questões importadas mantêm a numeração do caderno original, mesmo com anuladas omitidas. */
    private static int numeroNaProva(ProvaQuestao q) {
        if (q.getOrigem() != null && q.getOrigem().getNumber() != null) return q.getOrigem().getNumber();
        return q.getOrdem() + 1;
    }

    @Override
    public List<ImagemDeQuestao> imagens(UUID questao) {
        return questoes.findById(questao).map(QuestoesDeProvaJpa::imagens).orElse(List.of());
    }

    private static List<ImagemDeQuestao> imagens(ProvaQuestao q) {
        if (q.getOrigem() == null) return q.getImagens().stream().map(ImagemDeQuestao::embutida).toList();
        return q.getOrigem().getImages().stream()
                .map(i -> new ImagemDeQuestao(null, i.getStorageKey(), i.getContentType(), i.getAlternativeLabel()))
                .toList();
    }

    @Override
    public Optional<Boolean> respondidaPor(UUID questao, UUID aluno) {
        return questoes.findById(questao)
                .map(q -> submissoes.existsByProva_IdAndStudentId(q.getProva().getId(), aluno));
    }

    @Override
    public Optional<QuestaoReutilizavel> paraReuso(UUID questao) {
        return questoes.findById(questao).map(q -> {
            var atual = correcoes.paraCopia(q);
            var origem = q.getOrigem();
            if (origem == null) {
                return new QuestaoReutilizavel(atual.texto(), null, atual.correta(), alternativas(q), imagens(q), null);
            }
            var base = origem.getSharedText();
            String texto = atual.texto();
            if (base != null && texto.startsWith(base.text() + "\n\n")) {
                texto = texto.substring(base.text().length() + 2);
            }
            return new QuestaoReutilizavel(texto, base == null ? null : base.text(), atual.correta(),
                    alternativas(origem), imagens(q), origem.getTopic());
        });
    }

    private static List<QuestaoReutilizavel.Alternativa> alternativas(ProvaQuestao q) {
        List<QuestaoReutilizavel.Alternativa> lista = new ArrayList<>();
        for (char letra = 'A'; letra <= 'E'; letra++) {
            if (q.possuiAlternativa(letra)) lista.add(new QuestaoReutilizavel.Alternativa(letra, q.alternativa(letra)));
        }
        return lista;
    }

    /** A alternativa original pode ser só uma imagem, com texto vazio. */
    private static List<QuestaoReutilizavel.Alternativa> alternativas(ExamQuestion origem) {
        return origem.getAlternatives().stream()
                .map(a -> new QuestaoReutilizavel.Alternativa(a.getLabel(), a.getAlternativeText())).toList();
    }
}
