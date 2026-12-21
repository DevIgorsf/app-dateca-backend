package com.dat.dateca.questoes.infrastructure;

import com.dat.dateca.domain.question.ImageQuestion;
import com.dat.dateca.domain.question.QuestionMultipleChoice;
import com.dat.dateca.domain.question.QuestionMultipleChoiceRepository;
import com.dat.dateca.questoes.contracts.QuestaoAvulsa;
import com.dat.dateca.questoes.contracts.QuestoesAvulsas;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class QuestoesAvulsasJpa implements QuestoesAvulsas {
    private final QuestionMultipleChoiceRepository questoes;

    @Override
    @Transactional(readOnly = true)
    public Map<Long, QuestaoAvulsa> porId(Collection<Long> ids) {
        return questoes.findAllById(ids).stream().map(QuestoesAvulsasJpa::converter)
                .collect(Collectors.toMap(QuestaoAvulsa::id, Function.identity()));
    }

    private static QuestaoAvulsa converter(QuestionMultipleChoice q) {
        List<byte[]> imagens = q.getImages() == null ? List.of()
                : q.getImages().stream().map(ImageQuestion::getImagem).toList();
        return new QuestaoAvulsa(q.getId(), q.getStatement(), Arrays.asList(q.getAlternativeA(), q.getAlternativeB(),
                q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE()), q.getCorrectAnswer(), imagens);
    }
}
