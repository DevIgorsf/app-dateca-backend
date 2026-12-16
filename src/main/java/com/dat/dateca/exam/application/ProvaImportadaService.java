package com.dat.dateca.exam.application;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaPublicadaEvent;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.question.PointsEnum;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.exam.domain.Exam;
import com.dat.dateca.exam.domain.ExamQuestion;
import com.dat.dateca.importacao.domain.exceptions.PublishValidationException;
import com.dat.dateca.importacao.domain.ports.ExamPublicationRequest;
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
    private final ProvaRepository provas;
    private final UserRepository usuarios;
    private final StudentRepository alunos;
    private final ApplicationEventPublisher eventos;

    UUID criar(Exam exam, ExamPublicationRequest request) {
        return gravar(exam, request, null);
    }

    UUID gravar(Exam exam, ExamPublicationRequest request, Prova prova) {
        List<ProvaQuestaoForm> questoes = new ArrayList<>();
        List<ExamQuestion> origens = new ArrayList<>();
        for (int i = 0; i < request.questions().size(); i++) {
            var q = request.questions().get(i);
            if (q.annulled()) continue;
            questoes.add(converter(q));
            origens.add(exam.getQuestions().get(i));
        }
        if (questoes.isEmpty()) {
            throw new PublishValidationException("Inclua pelo menos uma questão não anulada.");
        }
        String disciplina = request.subjectArea();
        if (disciplina == null || disciplina.isBlank()) disciplina = "Geral";
        if (prova == null) {
            var form = new ProvaForm(request.title(), request.institution(), disciplina,
                    PointsEnum.REGULAR, null, questoes, null, null, null, null, VisibilidadeProva.TODOS, null);
            prova = new Prova(form, criador(request.publishedByUserId()), true);
            prova.registrarImportador(request.publishedByUserId());
        } else {
            prova.atualizar(new ProvaForm(request.title(), request.institution(), disciplina,
                    prova.getDificuldade(), prova.getCapaUrl(), questoes, prova.getDataAbertura(),
                    prova.getHoraAbertura(), prova.getDataEncerramento(), prova.getMaxParticipantes(),
                    prova.getVisibilidade(), null, prova.getDuracaoMinutos(), prova.isGabaritoAoFinal()), true);
        }
        for (int i = 0; i < origens.size(); i++) {
            prova.getQuestoes().get(i).vincularOrigem(origens.get(i));
        }
        boolean nova = prova.getId() == null;
        UUID id = provas.save(prova).getId();
        if (nova) {
            eventos.publishEvent(new ProvaPublicadaEvent(id));
        }
        return id;
    }

    private UUID criador(Long userId) {
        var usuario = usuarios.findById(userId).orElseThrow();
        if (usuario.getRoles() == RoleEnum.STUDENT) {
            var aluno = alunos.findByRegistrationNumber(usuario.getLogin());
            if (aluno == null) throw new PublishValidationException("Aluno não cadastrado.");
            return aluno.getId();
        }
        // Professores e administradores não têm um UUID de aluno.
        return UUID.nameUUIDFromBytes(("dateca:usuario:" + userId).getBytes(StandardCharsets.UTF_8));
    }

    static ProvaQuestaoForm converter(ExamPublicationRequest.QuestionPublicationData q) {
        var alternativas = new HashMap<Character, String>();
        for (var a : q.alternatives()) {
            if (a.label() < 'A' || a.label() > 'E' || a.text() == null || a.text().isBlank()
                    || alternativas.putIfAbsent(a.label(), a.text()) != null) {
                throw new PublishValidationException("Revise as alternativas de A a E da questão " + q.number());
            }
        }
        if (alternativas.size() < 2 || !alternativas.containsKey(q.correctAlternativeLabel())) {
            throw new PublishValidationException("Revise o gabarito da questão " + q.number());
        }
        return new ProvaQuestaoForm(q.statement(), alternativas.get('A'), alternativas.get('B'),
                alternativas.get('C'), alternativas.get('D'), alternativas.get('E'), q.correctAlternativeLabel(), null);
    }
}
