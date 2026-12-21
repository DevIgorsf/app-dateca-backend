package com.dat.dateca.importacao.application;

import com.dat.dateca.avaliacoes.contracts.PublicacaoExames;
import com.dat.dateca.identidade.contracts.AcessoContas;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.SituacaoAcesso;
import com.dat.dateca.importacao.domain.DestinoRascunho;
import com.dat.dateca.importacao.domain.ImportJob;
import com.dat.dateca.importacao.domain.ImportStatus;
import com.dat.dateca.importacao.domain.exceptions.ImportJobNotFoundException;
import com.dat.dateca.importacao.domain.exceptions.ImportJobStateConflictException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Destino dos rascunhos que professores deixaram antes de a importação passar a ser da administração. */
@Service
@RequiredArgsConstructor
@Transactional
public class RascunhosDeProfessores {
    private final ImportJobs jobs;
    private final ImportJobApplicationService importacao;
    private final PublicacaoExames publicacao;
    private final AcessoContas contas;

    /**
     * @param autor       login da conta, ou nulo se ela não existir mais
     * @param papel       antes, alunos também importavam. Só um professor recebe o rascunho de volta
     * @param impedimento primeiro problema a corrigir antes de devolver, ou nulo
     */
    public record Pendente(UUID id, String titulo, boolean pdf, int questoes, String autor, Papel papel,
                           String impedimento, LocalDateTime criadoEm) {}

    public enum Situacao { EM_ANALISE, EM_REVISAO, PUBLICADO, DEVOLVIDO, DESCARTADO }

    public record Proprio(UUID id, String titulo, int questoes, Situacao situacao, String observacao, LocalDateTime data) {}

    @Transactional(readOnly = true)
    public List<Pendente> pendentes() {
        return jobs.findByStatusAndDeletedAtIsNullOrderByCreatedAt(ImportStatus.AGUARDANDO_REVISAO).stream()
                .filter(j -> !importacao.deAdministrador(j))
                .map(j -> {
                    var conta = contas.consultar(j.getCreatedByUserId());
                    return new Pendente(j.getId(), titulo(j), j.getFileSizeBytes() > 0, questoes(j),
                            conta.map(SituacaoAcesso::login).orElse(null), conta.map(SituacaoAcesso::papel).orElse(null),
                            importacao.impedimento(j), j.getCreatedAt());
                })
                .toList();
    }

    /** @param autorizado o professor permitiu usar o material no banco oficial */
    public void decidir(long administrador, UUID id, DestinoRascunho destino, boolean autorizado, String observacao) {
        ImportJob job = jobs.reservar(id).filter(j -> !importacao.deAdministrador(j) || j.getDestino() != null)
                .orElseThrow(() -> new ImportJobNotFoundException("Importação não encontrada: " + id));
        if (!job.isReadyForReview() || job.getDestino() != null) {
            throw new ImportJobStateConflictException("O destino deste rascunho já foi decidido. Atualize a lista.");
        }
        if (destino == DestinoRascunho.OFICIAL && !autorizado) {
            throw new RequisicaoInvalidaException("Confirme que o autor autorizou o uso no banco oficial.");
        }
        if (destino == DestinoRascunho.DEVOLVER) {
            if (contas.consultar(job.getCreatedByUserId()).filter(c -> c.papel() == Papel.PROFESSOR).isEmpty()) {
                throw new ImportJobStateConflictException("Só é possível devolver a uma conta de professor.");
            }
            job.markPublished(publicacao.publicar(importacao.devolucao(job)).examId());
        }
        job.decidir(destino, administrador, observacao == null || observacao.isBlank() ? null : observacao.strip());
        if (destino == DestinoRascunho.DESCARTAR) job.markCancelled();
        jobs.save(job);
    }

    @Transactional(readOnly = true)
    public List<Proprio> doProfessor(long conta) {
        var emAnalise = jobs.findByCreatedByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(conta).stream()
                .filter(j -> !j.isPublished() && j.getStatus() != ImportStatus.ERRO)
                .map(j -> proprio(j, Situacao.EM_ANALISE, j.getCreatedAt()));
        var decididos = jobs.findByProfessorIdOrderByDecididoEmDesc(conta).stream()
                .map(j -> proprio(j, situacao(j), j.getDecididoEm()));
        return Stream.concat(emAnalise, decididos).toList();
    }

    private static Situacao situacao(ImportJob job) {
        if (job.getDeletedAt() != null) return Situacao.DESCARTADO;
        if (job.getDestino() == DestinoRascunho.DEVOLVER) return Situacao.DEVOLVIDO;
        return job.isPublished() ? Situacao.PUBLICADO : Situacao.EM_REVISAO;
    }

    private static Proprio proprio(ImportJob job, Situacao situacao, LocalDateTime data) {
        return new Proprio(job.getId(), titulo(job), questoes(job), situacao, job.getObservacao(), data);
    }

    private static String titulo(ImportJob job) {
        String titulo = job.getExamDraft() == null ? null : job.getExamDraft().getTitle();
        return titulo == null || titulo.isBlank() ? job.getOriginalFilename() : titulo;
    }

    private static int questoes(ImportJob job) {
        return job.getExamDraft() == null ? 0 : job.getExamDraft().getQuestions().size();
    }
}
