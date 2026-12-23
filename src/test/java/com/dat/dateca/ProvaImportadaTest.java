package com.dat.dateca;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentCadastro;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.student.StudentRegistration;
import com.dat.dateca.domain.student.StudentService;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.importacao.application.ImportJobApplicationService;
import com.dat.dateca.importacao.application.dto.UpdateAlternativeDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateExamDraftCommand;
import com.dat.dateca.importacao.application.dto.UpdateQuestionDraftCommand;
import com.dat.dateca.importacao.domain.*;
import com.dat.dateca.avaliacoes.contracts.PublicacaoInvalida;
import com.dat.dateca.importacao.infrastructure.persistence.ImportJobRepository;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Transactional
class ProvaImportadaTest {
    private static final com.dat.dateca.identidade.contracts.ContaAutenticada ADMIN =
            new com.dat.dateca.identidade.contracts.ContaAutenticada(0, com.dat.dateca.identidade.contracts.Papel.ADMIN);
    @Autowired ImportJobApplicationService importacao;
    @Autowired com.dat.dateca.importacao.application.EdicaoProvaService edicao;
    @Autowired ImportJobRepository jobs;
    @Autowired ProvaService provas;
    @Autowired com.dat.dateca.avaliacoes.application.TentativasProva tentativas;
    @Autowired StudentRepository alunos;
    @Autowired UserRepository usuarios;
    @Autowired FileStoragePort storage;
    @Autowired EntityManager em;
    @Autowired StudentService cadastro;
    @Autowired PasswordEncoder encoder;

    @Test
    void cadastroManualPermiteRetomarIncompletaSemPublicar() {
        var draft = importacao.createDraft("Manual", null, 42L);
        var id = draft.importJobId();
        var q = new UpdateQuestionDraftCommand(null, 1, "", false, null, null,
                List.of(new UpdateAlternativeDraftCommand('A', "")), true, null, "Saúde", null);
        var saved = importacao.updateDraft(id, new UpdateExamDraftCommand("Manual", null, null, null, null, List.of(q)));
        assertThat(saved.questions().getFirst().id()).isNotNull();
        em.clear();
        assertThat(importacao.getDraft(id).questions().getFirst().topic()).isEqualTo("Saúde");
        assertThat(importacao.getDraft(id).questions().getFirst().needsReview()).isTrue();
        assertThat(importacao.drafts(42L)).anyMatch(s -> s.id().equals(id) && !s.pdf());
        assertThat(importacao.drafts(43L)).noneMatch(s -> s.id().equals(id));
        assertThatThrownBy(() -> importacao.publish(id, 42L)).isInstanceOf(PublicacaoInvalida.class);
    }

    @Test
    void pdfAssistidoAbreDiretoNoRascunho() throws Exception {
        try (var stream = getClass().getResourceAsStream("/importacao/2025_caderno_1_preliminar.pdf")) {
            var pdf = new org.springframework.mock.web.MockMultipartFile("file", "original.pdf", "application/pdf", stream);
            var draft = importacao.createDraft("Com PDF", pdf, 42L);
            var id = draft.importJobId();
            try {
                assertThat(importacao.original(id)).isEqualTo(pdf.getBytes());
                assertThat(importacao.drafts(42L)).anyMatch(s -> s.id().equals(id) && s.pdf());
                assertThat(draft.questions()).isEmpty();
            } finally {
                storage.delete(jobs.findById(id).orElseThrow().getStorageKey());
            }
        }
    }

    @Test
    void alunoEscolheSenhaSemDependerDeEmail() {
        String senha = UUID.randomUUID().toString();
        cadastro.cadastroAluno(new StudentRegistration(987654322L, "Novo aluno", "123", "aluno@example.org", senha));
        em.flush();
        em.clear();
        var usuario = usuarios.findByLogin("987654322");
        assertThat(encoder.matches(senha, usuario.getPassword())).isTrue();
        assertThat(alunos.findByRegistrationNumber("987654322").getName()).isEqualTo("Novo aluno");
    }

    private ImportJob preparar(Long autor, String imagem, Character correta) {
        var job = new ImportJob("teste.pdf", 100L, "teste", autor);
        var draft = new ExamDraft("Simulado", null, 2026, null, "Física", null);
        var questao = new QuestionDraft(1, "Enunciado", false, correta, 1, false, 0);
        questao.addAlternative(new AlternativeDraft('A', "Uma", 0));
        questao.addAlternative(new AlternativeDraft('B', "Duas", 1));
        if (imagem != null) questao.addImage(new QuestionImageDraft(imagem, "image/png", 0));
        draft.addQuestion(questao);
        job.attachDraft(draft);
        return jobs.saveAndFlush(job);
    }

    @Test
    void textoBaseSobreviveAoRascunhoESeparaAPublicacaoDeEdicoesPosteriores() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        var job = preparar(autor.getId(), null, 'A');
        var base = new com.dat.dateca.shared.SharedText(UUID.randomUUID(), "Caso clínico");
        var alternativas = List.of(new UpdateAlternativeDraftCommand('A', "Sim"), new UpdateAlternativeDraftCommand('B', "Não"));
        var um = new UpdateQuestionDraftCommand(null, 1, "Primeira", false, 'A', 1, alternativas, false, null, null, base);
        var dois = new UpdateQuestionDraftCommand(null, 2, "Segunda", false, 'B', 2, alternativas, false, null, null, base);
        var cmd = new UpdateExamDraftCommand("Caso", null, 2026, null, null, List.of(um, dois));
        importacao.updateDraft(job.getId(), cmd);
        em.clear();
        assertThat(importacao.getDraft(job.getId()).questions()).allMatch(q -> base.equals(q.sharedText()));
        var id = importacao.publish(job.getId(), autor.getId(), true).provaId();
        em.flush();
        em.clear();
        var aluno = tentativas.abrir(id, null);
        assertThat(aluno.questoes()).allMatch(q -> base.equals(q.sharedText()));
        assertThat(aluno.questoes().getFirst().statement()).isEqualTo("Caso clínico\n\nPrimeira");
        assertThat(edicao.abrir(ADMIN, id).draft().questions().getFirst().statement()).isEqualTo("Primeira");
        var avulsa = new UpdateQuestionDraftCommand(null, 1, "Independente", false, 'A', 1, alternativas);
        edicao.salvar(ADMIN, id, new UpdateExamDraftCommand("Caso", null, 2026, null, null, List.of(avulsa, dois)), false);
        em.flush();
        em.clear();
        assertThat(edicao.abrir(ADMIN, id).draft().questions().getFirst().sharedText()).isNull();
        assertThat(edicao.abrir(ADMIN, id).publicada().questions().getFirst().statement()).isEqualTo("Primeira");
        assertThat(edicao.abrir(ADMIN, id).publicada().questions().getFirst().sharedText()).isEqualTo(base);
        assertThat(tentativas.abrir(id, null).questoes().getFirst().sharedText()).isEqualTo(base);
    }

    @Test
    void edicaoPublicaNovaVersaoEPreservaTentativasRespostasERankings() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        var aluno = alunos.save(new Student(new StudentCadastro(987654319L, "Teste", "123", "editar@example.org")));
        String imagem = storage.store(new byte[]{1, 2, 3}, "edicao.png");
        try {
            var job = preparar(autor.getId(), imagem, 'A');
            var publicado = importacao.publish(job.getId(), autor.getId(), true);
            var id = publicado.provaId();
            em.flush();
            em.clear();
            var original = edicao.abrir(ADMIN, id).draft().questions().getFirst();
            var alternativas = List.of(new UpdateAlternativeDraftCommand('A', "Sim"),
                    new UpdateAlternativeDraftCommand('B', "Não"));
            var atualizada = new UpdateQuestionDraftCommand(original.id(), 1, "Corrigida", false, 'B', 1, alternativas);
            var nova = new UpdateQuestionDraftCommand(null, 2, "Adicionada", false, 'A', 2, alternativas);
            var comando = new UpdateExamDraftCommand("Título editado", null, 2026, null, "Física", List.of(atualizada, nova));
            edicao.salvar(ADMIN, id, comando, false);
            em.flush();
            em.clear();
            var revisao = edicao.abrir(ADMIN, id);
            assertThat(revisao.draft().questions()).hasSize(2);
            assertThat(revisao.publicada().questions()).hasSize(1);
            var referencia = revisao.publicada().questions().getFirst();
            assertThat(referencia.id()).isEqualTo(original.id());
            assertThat(referencia.statement()).isEqualTo("Enunciado");
            assertThat(referencia.correctAlternativeLabel()).isEqualTo('A');
            assertThat(referencia.images()).isEqualTo(original.images());
            assertThat(provas.buscarDetalheAdmin(id).questoes()).hasSize(1);
            var outro = alunos.save(new Student(new StudentCadastro(987654329L, "Outro", "123", "outro@example.org")));
            var antiga = tentativas.abrir(id, aluno.getId());
            var marcadas = List.of(new ProvaRespostaForm(antiga.questoes().getFirst().id(), 'A'));
            tentativas.salvarRascunho(id, new ProvaRascunhoForm(marcadas), aluno.getId());
            var anterior = tentativas.responder(id, new ProvaResponderForm(marcadas), outro.getId());
            var atual = edicao.salvar(ADMIN, id, comando, true).provaId();
            em.flush();
            em.clear();

            assertThat(atual).isNotEqualTo(id);
            assertThat(provas.buscarDetalheAdmin(id).proximaVersaoId()).isEqualTo(atual);
            assertThat(provas.buscarDetalheAdmin(atual).versaoAnteriorId()).isEqualTo(id);
            assertThat(edicao.abrir(ADMIN, atual).versao()).isEqualTo(2);
            assertThat(edicao.abrir(ADMIN, atual).publicada().questions()).extracting(q -> q.statement())
                    .containsExactly("Corrigida", "Adicionada");
            assertThat(tentativas.abrir(id, aluno.getId()).tentativa().respostas()).isEqualTo(marcadas);
            assertThat(tentativas.resultado(id, outro.getId())).isEqualTo(anterior);
            assertThat(provas.listarPublicas(aluno.getId())).extracting(ProvaResumoDTO::id).contains(id, atual);
            assertThat(provas.listarPublicas(null)).extracting(ProvaResumoDTO::id).contains(atual).doesNotContain(id);
            assertThat(tentativas.responder(id, new ProvaResponderForm(marcadas), aluno.getId()).acertos()).isOne();
            assertThat(provas.ranking(id, aluno.getId())).hasSize(2);
            assertThat(provas.ranking(atual, aluno.getId())).isEmpty();

            var prova = tentativas.abrir(atual, aluno.getId());
            assertThat(prova.titulo()).isEqualTo("Título editado · Versão 2");
            assertThat(prova.questoes()).extracting(ProvaQuestaoAlunoDTO::statement).containsExactly("Corrigida", "Adicionada");
            assertThat(prova.questoes().getFirst().imagens()).containsExactly("data:image/png;base64,AQID");
            var resposta = new ProvaRespostaForm(prova.questoes().getFirst().id(), 'B');
            assertThat(tentativas.responder(atual, new ProvaResponderForm(List.of(resposta)), aluno.getId()).acertos()).isOne();
            assertThat(tentativas.resultado(id, aluno.getId()).totalQuestoes()).isOne();
            var terceira = edicao.salvar(ADMIN, atual, comando, true).provaId();
            em.flush();
            em.clear();
            assertThat(edicao.abrir(ADMIN, terceira).versao()).isEqualTo(3);
            assertThat(provas.buscarDetalheAdmin(atual).proximaVersaoId()).isEqualTo(terceira);
            assertThat(provas.ranking(atual, aluno.getId())).hasSize(1);
            var novo = alunos.save(new Student(new StudentCadastro(987654330L, "Novo", "123", "novo@example.org")));
            assertThat(provas.listarPublicas(novo.getId())).extracting(ProvaResumoDTO::id).contains(terceira).doesNotContain(atual, id);
            assertThatThrownBy(() -> tentativas.abrir(id, novo.getId())).isInstanceOf(ProvaConflitoException.class);
            assertThatThrownBy(() -> edicao.salvar(ADMIN, id, comando, true))
                    .isInstanceOf(com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException.class);
        } finally {
            storage.delete(imagem);
        }
    }

    @Test
    void imagemDeAlternativaSemTextoAcompanhaResposta() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        String chave = storage.store(new byte[]{1, 2, 3}, "opcao.png");
        try {
            var job = preparar(autor.getId(), chave, 'B');
            var original = job.getExamDraft().getQuestions().getFirst();
            var figura = original.getImages().getFirst().getId();
            var q = new UpdateQuestionDraftCommand(original.getId(), 1, "Escolha", false, 'B', 1,
                    List.of(new UpdateAlternativeDraftCommand('A', "Uma", List.of()),
                            new UpdateAlternativeDraftCommand('B', "", List.of(figura))));
            importacao.updateDraft(job.getId(), new UpdateExamDraftCommand("Teste", null, null, null, null, List.of(q)));
            em.flush();
            em.clear();
            assertThat(importacao.getDraft(job.getId()).questions().getFirst().images().getFirst().alternativeLabel()).isEqualTo('B');
            var resultado = importacao.publish(job.getId(), autor.getId(), true);
            em.flush();
            em.clear();
            var aluno = alunos.save(new Student(new StudentCadastro(987654325L, "Teste", "123", "figura@example.org")));
            var item = tentativas.abrir(resultado.provaId(), aluno.getId()).questoes().getFirst();
            assertThat(item.imagens()).isEmpty();
            assertThat(item.imagensAlternativas().get('B')).containsExactly("data:image/png;base64,AQID");
            var respostas = new ProvaResponderForm(List.of(new ProvaRespostaForm(item.id(), 'B')));
            assertThat(tentativas.responder(resultado.provaId(), respostas, aluno.getId()).acertos()).isOne();
        } finally {
            storage.delete(chave);
        }
    }

    @Test
    void revisaoPublicacaoResolucaoERanking() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.PROFESSOR));
        var aluno = alunos.save(new Student(new StudentCadastro(987654321L, "Teste", "123", "teste@example.org")));
        String imagem = storage.store(new byte[]{1, 2, 3}, "teste.png");
        try {
            var job = preparar(autor.getId(), imagem, 'A');
            var id = job.getExamDraft().getQuestions().getFirst().getId();
            var questao = new UpdateQuestionDraftCommand(id, 1, "Revisada", false, 'B', 1,
                    List.of(new UpdateAlternativeDraftCommand('A', "Uma"), new UpdateAlternativeDraftCommand('B', "Duas")));
            importacao.updateDraft(job.getId(), new UpdateExamDraftCommand("Simulado", null, 2026, null, "Física", List.of(questao)));
            var resultado = importacao.publish(job.getId(), autor.getId(), true);
            em.flush();
            em.clear();
            var prova = resultado.provaId();
            assertThat(provas.listarPublicas(aluno.getId())).extracting(ProvaResumoDTO::id).contains(prova);
            var item = tentativas.abrir(prova, aluno.getId()).questoes().getFirst();
            assertThat(item.statement()).isEqualTo("Revisada");
            assertThat(item.imagens()).containsExactly("data:image/png;base64,AQID");
            var respostas = new ProvaResponderForm(List.of(new ProvaRespostaForm(item.id(), 'B')));
            assertThat(tentativas.responder(prova, respostas, aluno.getId()).acertos()).isOne();
            assertThat(provas.ranking(prova, aluno.getId())).extracting(ProvaRankingDTO::studentId).containsExactly(aluno.getId());
            assertThatThrownBy(() -> tentativas.responder(prova, respostas, aluno.getId())).isInstanceOf(ProvaConflitoException.class);
        } finally {
            storage.delete(imagem);
        }
    }

    @Test
    void disponibilizaExameDoAcervoUmaUnicaVez() {
        var autor = usuarios.save(new User(null, UUID.randomUUID().toString(), "teste", RoleEnum.ADMIN));
        var job = preparar(autor.getId(), null, 'A');
        var exame = importacao.publish(job.getId(), autor.getId()).examId();
        var prova = edicao.disponibilizar(exame);
        em.flush();
        em.clear();
        assertThat(edicao.disponibilizar(exame)).isEqualTo(prova);
        assertThat(provas.buscarDetalheAdmin(prova).questoes()).hasSize(1);
    }

    @Test
    void semOpcaoDeAtividadeMantemApenasExame() {
        var job = preparar(1L, null, null);
        assertThat(importacao.publish(job.getId(), 1L).provaId()).isNull();
    }

    @Test
    void semGabaritoNaoCriaAtividade() {
        var job = preparar(1L, null, null);
        assertThatThrownBy(() -> importacao.publish(job.getId(), 1L, true))
                .isInstanceOf(PublicacaoInvalida.class);
    }
}
