package com.dat.dateca.exam.application;

import java.util.Map;
import com.dat.dateca.questoes.contracts.Classificacoes;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.avaliacoes.contracts.ExamPublicationRequest;
import com.dat.dateca.avaliacoes.contracts.PublicacaoInvalida;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaPublicadaEvent;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.exam.domain.Exam;
import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.identidade.contracts.AcessoContas;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class ProvaImportadaService {
    private final AcervoExames acervo;
    private final AcessoContas contas;
    private final AlunosDaConta alunos;
    private final ApplicationEventPublisher eventos;
    private final Classificacoes classificacoes;

    UUID gravar(Exam exam, ExamPublicationRequest request, Prova anterior) {
        Prova prova;
        List<ProvaQuestaoForm> questoes = new ArrayList<>();
        List<ExamQuestion> origens = new ArrayList<>();
        for (int i = 0; i < request.questions().size(); i++) {
            var q = request.questions().get(i);
            if (q.annulled()) continue;
            questoes.add(converter(q));
            origens.add(exam.getQuestions().get(i));
        }
        if (questoes.isEmpty()) {
            throw new PublicacaoInvalida("Inclua pelo menos uma questão não anulada.");
        }
        String disciplina = request.subjectArea();
        if (disciplina == null || disciplina.isBlank()) disciplina = "Geral";
        if (anterior == null) {
            var form = new ProvaForm(request.title(), request.institution(), disciplina,
                    PointsEnum.REGULAR, null, questoes, null, null, null, null,
                    request.soDoAutor() ? VisibilidadeProva.TURMA : VisibilidadeProva.TODOS, null);
            var papel = contas.consultar(request.publishedByUserId()).orElseThrow().papel();
            prova = new Prova(form, criador(request.publishedByUserId(), papel), true);
            if (papel == Papel.ADMIN) prova.tornarOficial();
            prova.registrarImportador(request.publishedByUserId());
            prova.classificar(request.segmentoId());
        } else {
            prova = new Prova(new ProvaForm(request.title(), request.institution(), disciplina,
                    anterior.getDificuldade(), anterior.getCapaUrl(), questoes, anterior.getDataAbertura(),
                    anterior.getHoraAbertura(), anterior.getDataEncerramento(), anterior.getMaxParticipantes(),
                    anterior.getVisibilidade(), null, anterior.getDuracaoMinutos(), anterior.isGabaritoAoFinal()),
                    anterior.getCriadorId(), true);
            prova.registrarImportador(anterior.getUsuarioImportadorId());
            prova.classificar(anterior.getSegmentoId());
            if (anterior.isOficial()) prova.tornarOficial();
        }
        for (int i = 0; i < origens.size(); i++) {
            prova.getQuestoes().get(i).vincularOrigem(origens.get(i));
        }
        UUID id = acervo.gravar(prova).getId();
        if (anterior != null) {
            prova.suceder(anterior);
            herdarClassificacao(anterior, prova);
        }
        eventos.publishEvent(new ProvaPublicadaEvent(id));
        return id;
    }

    /** A nova versão mantém disciplina, especialidade e assunto das questões que continuam nela. */
    private void herdarClassificacao(Prova anterior, Prova nova) {
        Map<UUID, UUID> porRascunho = new HashMap<>();
        for (var q : anterior.getQuestoes()) {
            if (q.getOrigem() != null) porRascunho.put(q.getOrigem().getSourceDraftQuestionId(), q.getId());
        }
        for (var q : nova.getQuestoes()) {
            UUID rascunho = q.getOrigem().getSourceDraftQuestionId();
            if (rascunho != null && porRascunho.containsKey(rascunho)) {
                classificacoes.copiar(porRascunho.get(rascunho).toString(), q.getId());
            }
        }
    }

    private UUID criador(Long userId, Papel papel) {
        if (papel == Papel.STUDENT) {
            return alunos.alunoDaConta(new ContaAutenticada(userId, papel))
                    .orElseThrow(() -> new PublicacaoInvalida("Aluno não cadastrado."));
        }
        // Professores e administradores não têm um UUID de aluno.
        return UUID.nameUUIDFromBytes(("dateca:usuario:" + userId).getBytes(StandardCharsets.UTF_8));
    }

    static ProvaQuestaoForm converter(ExamPublicationRequest.QuestionPublicationData q) {
        var alternativas = new HashMap<Character, String>();
        for (var a : q.alternatives()) {
            // O modelo de resolução identifica alternativas disponíveis pelo texto.
            String texto = a.text();
            if (texto != null && texto.isBlank() && q.images().stream()
                    .anyMatch(img -> Character.valueOf(a.label()).equals(img.alternativeLabel()))) {
                texto = "Ver imagem";
            }
            if (a.label() < 'A' || a.label() > 'E' || texto == null || texto.isBlank()
                    || alternativas.putIfAbsent(a.label(), texto) != null) {
                throw new PublicacaoInvalida("Revise as alternativas de A a E da questão " + q.number());
            }
        }
        if (alternativas.size() < 2 || !alternativas.containsKey(q.correctAlternativeLabel())) {
            throw new PublicacaoInvalida("Revise o gabarito da questão " + q.number());
        }
        return new ProvaQuestaoForm(q.statement(), alternativas.get('A'), alternativas.get('B'),
                alternativas.get('C'), alternativas.get('D'), alternativas.get('E'), q.correctAlternativeLabel(), null);
    }
}
