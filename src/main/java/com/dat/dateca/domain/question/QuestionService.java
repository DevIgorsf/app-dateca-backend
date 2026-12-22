package com.dat.dateca.domain.question;

import com.dat.dateca.questoes.contracts.QuestaoQuizRespondidaEvent;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.Pagina;


import com.dat.dateca.domain.course.Course;
import com.dat.dateca.domain.course.CourseRepository;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorRepository;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.PontuacaoDeAlunos;
import com.dat.dateca.questoes.contracts.QuestaoDeProva;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityNotFoundException;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class QuestionService {
    @Autowired
    private com.dat.dateca.domain.question.BancoEditorialService editorial;

    @Autowired
    private QuestionMultipleChoiceRepository questionMultipleChoiceRepository;

    @Autowired
    private ProfessorRepository professorRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private AlunosDaConta alunos;

    @Autowired
    private PontuacaoDeAlunos pontuacao;

    @Autowired
    private ImageQuestionRepository imageQuestionRepository;

    @Autowired
    private QuestionAnswerResultRepository questionAnswerResultRepository;

    @Autowired
    private QuestoesDeProva questoesDeProva;

    @Autowired
    private FileStoragePort storage;

    @Autowired
    private ApplicationEventPublisher eventos;

    public QuestionMultipleDTO createQuestion(QuestionForm questionForm, ContaAutenticada conta) {
        Professor professor = professorRepository.findByUsuarioId(conta.contaId());
        Course course = courseRepository.findById(questionForm.course()).get();
        QuestionMultipleChoice question = new QuestionMultipleChoice(questionForm, professor, course);
        questionMultipleChoiceRepository.save(question);
        return new QuestionMultipleDTO(question);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Pagina<QuestionMultipleAllDTO> listar(ContaAutenticada conta, int page, int size, String sort) {
        var pedido = Pagina.pedido(page, size, sort, "id", "statement", "pointsEnum", "course.name");
        var resultado = conta.papel() == Papel.ADMIN ? questionMultipleChoiceRepository.findAll(pedido)
                : questionMultipleChoiceRepository.findByProfessorCreate_UsuarioId(conta.contaId(), pedido);
        return new Pagina<>(resultado.map(QuestionMultipleAllDTO::new));
    }

    public QuestionMultipleDTO getQuestion(ContaAutenticada conta, Long id) {
        return new QuestionMultipleDTO(editavel(conta, id));
    }

    private QuestionMultipleChoice editavel(ContaAutenticada usuario, Long id) {
        var questao = questionMultipleChoiceRepository.findById(id).orElseThrow(EntityNotFoundException::new);
        if (usuario.papel() != Papel.ADMIN &&
                (usuario.papel() != Papel.PROFESSOR ||
                        !Long.valueOf(usuario.contaId()).equals(questao.getContaDoAutor()))) {
            throw new org.springframework.security.access.AccessDeniedException("Questão de outro autor.");
        }
        return questao;
    }

    @Transactional
    public QuestionMultipleDTO updateQuestion(ContaAutenticada usuario, Long id, QuestionForm questionUpdate) {
        var questionMultipleChoice = editavel(usuario, id);
        Course course = courseRepository.findById(questionUpdate.course()).get();
        questionMultipleChoice.updateQuestionMultipleChoice(questionUpdate, course);
        questionMultipleChoiceRepository.save(questionMultipleChoice);

        return new QuestionMultipleDTO(questionMultipleChoice);
    }

    @Transactional
    public String deleteQuestion(ContaAutenticada usuario, Long id) {
        QuestionMultipleChoice questionMultipleChoice = editavel(usuario, id);
        questionMultipleChoiceRepository.delete(questionMultipleChoice);

        return "Excluido com sucesso";
    }

    @Transactional(readOnly = true)
    public QuestionMultipleChoiceRandDTO getQuestionAleatoria(ContaAutenticada conta) {
        var aluno = alunos.idDoAluno(conta);
        var agora = LocalDateTime.now();
        var deProvas = questoesDeProva.abertasAoQuiz(aluno, agora);
        if (deProvas.isEmpty()) {
            throw new EntityNotFoundException("Nenhuma questão disponível para o quiz");
        }
        return paraResponder(questaoDeProva(deProvas.get(ThreadLocalRandom.current().nextInt(deProvas.size())), aluno, agora));
    }

    /** Questão do quiz já escolhida, sem o gabarito. Vazio se ela não estiver mais aberta ao quiz para o aluno. */
    @Transactional(readOnly = true)
    public java.util.Optional<QuestionMultipleChoiceRandDTO> doQuiz(UUID id, UUID aluno) {
        return questoesDeProva.abertaAoQuiz(id, aluno, LocalDateTime.now()).map(this::paraResponder);
    }

    /** Gabarito e comentário de uma questão do quiz já respondida. */
    @Transactional(readOnly = true)
    public java.util.Optional<QuestionAnswerDTO> correcao(UUID id, UUID aluno, char escolhida) {
        return questoesDeProva.abertaAoQuiz(id, aluno, LocalDateTime.now()).map(q -> new QuestionAnswerDTO(
                Character.toUpperCase(q.gabarito()), escolhida,
                Character.toUpperCase(q.gabarito()) == Character.toUpperCase(escolhida),
                editorial.comentarios(java.util.List.of(id.toString())).get(id.toString())));
    }

    private QuestionMultipleChoiceRandDTO paraResponder(QuestaoDeProva questao) {
        return new QuestionMultipleChoiceRandDTO(questao, questoesDeProva.imagens(questao.id()).stream()
                .map(i -> i.chave() == null ? new ImageQuestionDTO(null, null, i.conteudo(), "image/jpeg", null)
                        : new ImageQuestionDTO(null, null, storage.load(i.chave()), i.contentType(), i.alternativa()))
                .toList());
    }

    private QuestaoDeProva questaoDeProva(UUID id, UUID aluno, LocalDateTime agora) {
        return questoesDeProva.abertaAoQuiz(id, aluno, agora)
                .orElseThrow(() -> new EntityNotFoundException("Questão indisponível para o quiz"));
    }

    @Transactional
    public QuestionAnswerDTO answerQuestion(String id, String answer, ContaAutenticada conta) {
        if (answer == null || !answer.matches("[A-Ea-e]")) {
            throw new QuestaoInvalidaException("Selecione uma alternativa válida");
        }
        char escolha = Character.toUpperCase(answer.charAt(0));
        // Questões avulsas são próprias do autor e não entram no quiz.
        if (id.matches("[0-9]+")) throw new EntityNotFoundException("Questão indisponível para o quiz");
        final UUID provaId;
        try {
            provaId = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new QuestaoInvalidaException("Identificador de questão inválido");
        }
        var aluno = alunos.idDoAluno(conta);
        var q = questaoDeProva(provaId, aluno, LocalDateTime.now());
        if (!q.possuiAlternativa(escolha)) {
            throw new QuestaoInvalidaException("Selecione uma alternativa válida");
        }
        char gabarito = Character.toUpperCase(q.gabarito());
        var resultado = new QuestionAnswerResult(q.id(), escolha == gabarito);
        // Professores e administradores podem testar o quiz, mas só respostas de alunos pontuam e entram nas estatísticas.
        if (aluno != null) {
            if (resultado.getCorrect()) {
                pontuacao.creditar(aluno, q.dificuldade().getKey());
            }
            questionAnswerResultRepository.save(resultado);
            eventos.publishEvent(new QuestaoQuizRespondidaEvent(aluno, provaId, escolha));
        }
        return new QuestionAnswerDTO(gabarito, escolha, resultado.getCorrect(), editorial.comentarios(java.util.List.of(id)).get(id));
    }

    public Long getQuestionData() {
        return questionMultipleChoiceRepository.count();
    }

    public QuestionMultipleChoice salvarImagens(
            ContaAutenticada conta,
            MultipartFile[] files,
            String statement,
            String pointsEnum,
            Long course,
            Character correctAnswer,
            String alternativeA,
            String alternativeB,
            String alternativeC,
            String alternativeD,
            String alternativeE) throws IOException {

        Professor professor = professorRepository.findByUsuarioId(conta.contaId());
        Course courseSaved = courseRepository.findById(course).get();

        var questionMultipleChoice = new QuestionMultipleChoice(statement,
                PointsEnum.fromString(pointsEnum),
                courseSaved,
                professor,
                correctAnswer,
                alternativeA,
                alternativeB,
                alternativeC,
                alternativeD,
                alternativeE);

        questionMultipleChoiceRepository.save(questionMultipleChoice);

        List<ImageQuestion> imagensSalvas = new ArrayList<>();

        for (MultipartFile file : files) {
            ImageQuestion imagem = new ImageQuestion();
            imagem.setNome(file.getOriginalFilename());
            imagem.setImagem(file.getBytes());
            imagem.setQuestion(questionMultipleChoice);

            imagensSalvas.add(imagem);
        }

        imageQuestionRepository.saveAll(imagensSalvas);

        return questionMultipleChoice;
    }

    @Transactional(rollbackFor = IOException.class)
    public QuestionMultipleAllDTO updateImagens(
            ContaAutenticada usuario,
            Long id,
            MultipartFile[] files,
            String statement,
            String pointsEnum,
            Long course,
            Character correctAnswer,
            String alternativeA,
            String alternativeB,
            String alternativeC,
            String alternativeD,
            String alternativeE) throws IOException {

        QuestionMultipleChoice questionMultipleChoice = editavel(usuario, id);

        Course courseSaved = courseRepository.findById(course).orElse(null);

        if (courseSaved == null) {
            throw new RuntimeException("Curso não encontrado com ID: " + course);
        }

        questionMultipleChoice.updateQuestionMultipleChoice(
                new QuestionForm(
                        statement,
                        PointsEnum.fromString(pointsEnum),
                        courseSaved.getId(),
                        correctAnswer,
                        alternativeA,
                        alternativeB,
                        alternativeC,
                        alternativeD,
                        alternativeE
                ),
                courseSaved
        );

        questionMultipleChoice.getImages().clear();

        for (MultipartFile file : files) {
            ImageQuestion imagem = new ImageQuestion();
            imagem.setNome(file.getOriginalFilename());
            imagem.setImagem(file.getBytes());
            imagem.setQuestion(questionMultipleChoice);
            questionMultipleChoice.getImages().add(imagem);
        }

        questionMultipleChoiceRepository.save(questionMultipleChoice);

        return new QuestionMultipleAllDTO(questionMultipleChoice);
    }

    public QuestionResultDTO getQuestionResult() {
        var questionAnswerResult = questionAnswerResultRepository.findAll();

        return new QuestionResultDTO(questionAnswerResult);
    }
}
