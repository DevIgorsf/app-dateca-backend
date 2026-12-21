package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.avaliacoes.contracts.EntregaDeProva;
import com.dat.dateca.avaliacoes.contracts.EntregasDeProva;
import com.dat.dateca.avaliacoes.contracts.QuestaoAplicada;
import com.dat.dateca.avaliacoes.contracts.QuestaoDoAluno;
import com.dat.dateca.avaliacoes.contracts.QuestoesAplicadas;
import com.dat.dateca.avaliacoes.contracts.TextoBase;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.shared.storage.FileStoragePort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class QuestoesAplicadasJpa implements QuestoesAplicadas, EntregasDeProva {
    private final ProvaQuestaoRepository questoes;
    private final ProvaSubmissaoRepository submissoes;
    private final FileStoragePort storage;
    private final Clock clock;

    @Override
    public Map<UUID, QuestaoAplicada> porIds(Collection<UUID> ids) {
        Map<UUID, QuestaoAplicada> encontradas = new HashMap<>();
        questoes.findAllById(ids).forEach(q -> encontradas.put(q.getId(), converter(q)));
        return encontradas;
    }

    @Override
    public Optional<QuestaoAplicada> porOrigem(UUID origem) {
        return questoes.findFirstByOrigem_Id(origem).map(this::converter);
    }

    @Override
    public Optional<QuestaoDoAluno> paraAluno(UUID questao) {
        return questoes.findById(questao).map(q -> ProvaQuestaoAlunoDTO.de(q, storage)).map(q -> new QuestaoDoAluno(
                q.id(), q.statement(), q.alternativeA(), q.alternativeB(), q.alternativeC(), q.alternativeD(),
                q.alternativeE(), q.imagens(), q.ordem(), q.imagensAlternativas(),
                q.sharedText() == null ? null : new TextoBase(q.sharedText().groupId(), q.sharedText().text())));
    }

    @Override
    public Optional<EntregaDeProva> entrega(UUID submissao) {
        return submissoes.findById(submissao).map(s -> {
            Map<UUID, Character> respostas = new HashMap<>();
            s.getRespostas().forEach(r -> respostas.put(r.getProvaQuestaoId(), r.getRespostaEscolhida()));
            // respondidoEm é gravado com LocalDateTime.now(), no fuso da JVM.
            return new EntregaDeProva(s.getId(), s.getStudentId(),
                    s.getRespondidoEm().atZone(ZoneId.systemDefault()).toInstant(), respostas,
                    s.getProva().getQuestoes().stream().map(this::converter).toList());
        });
    }

    @Override
    public List<UUID> depoisDe(UUID cursor, int limite) {
        return submissoes.idsDepoisDe(cursor == null ? new UUID(0, 0) : cursor, Limit.of(limite));
    }

    private QuestaoAplicada converter(ProvaQuestao q) {
        var prova = q.getProva();
        var letras = new TreeSet<Character>();
        for (char letra = 'A'; letra <= 'E'; letra++) if (q.possuiAlternativa(letra)) letras.add(letra);
        return new QuestaoAplicada(q.getId(), prova.getId(), prova.getTitulo(), prova.getDisciplina(),
                q.getOrigem() == null ? null : q.getOrigem().getId(), q.topico(), q.getStatement(), q.getComment(),
                q.getCorrectAnswer(), q.isAnulada(), letras, prova.gabaritoVisivelAPartir(clock));
    }
}
