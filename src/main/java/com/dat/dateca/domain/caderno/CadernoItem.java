package com.dat.dateca.domain.caderno;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Questão errada pelo aluno, na fila de revisão espaçada. Uma por questão: a mesma questão importada em várias
 * provas (mesma origem) é um item só.
 */
@Entity
@Table(name = "caderno_item",
        uniqueConstraints = @UniqueConstraint(name = "uq_caderno_aluno_questao", columnNames = {"student_id", "chave_questao"}),
        indexes = @Index(name = "idx_caderno_aluno_revisao", columnList = "student_id, concluido_em, proxima_revisao"))
@Getter
@NoArgsConstructor
public class CadernoItem {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    /** Origem da questão quando ela foi importada; senão, a própria questão da prova. */
    @Column(name = "chave_questao", nullable = false)
    private UUID chaveQuestao;

    /** Questão mostrada na revisão. Pode sumir quando a prova é editada; aí a origem é usada para achar outra. */
    @Column(name = "prova_questao_id", nullable = false)
    private UUID provaQuestaoId;

    @Column(name = "origem_id")
    private UUID origemId;

    @Column(nullable = false)
    private String topico;

    private String disciplina;

    @Column(nullable = false)
    private int caixa;

    @Column(name = "acertos_seguidos", nullable = false)
    private int acertosSeguidos;

    /** Dia de Brasília em que a revisão vence. Nulo quando a questão saiu do caderno. */
    @Column(name = "proxima_revisao")
    private LocalDate proximaRevisao;

    /**
     * Prova em modo prova ainda não encerrada: o item só aparece depois que o gabarito é liberado, senão o caderno
     * entregaria quais questões o aluno errou.
     */
    @Column(name = "visivel_a_partir")
    private LocalDate visivelAPartir;

    @Column(nullable = false)
    private int erros;

    public void retirarErro() { erros--; }

    @Column(nullable = false)
    private int revisoes;

    @Column(name = "adicionado_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant adicionadoEm;

    @Column(name = "ultima_revisao_em", columnDefinition = "DATETIME(6)")
    private Instant ultimaRevisaoEm;

    @Column(name = "concluido_em", columnDefinition = "DATETIME(6)")
    private Instant concluidoEm;

    public CadernoItem(UUID studentId, UUID provaQuestaoId, UUID origemId, String topico, String disciplina,
                       LocalDate dia, LocalDate visivelAPartir, Instant agora) {
        this.studentId = studentId;
        this.chaveQuestao = origemId != null ? origemId : provaQuestaoId;
        this.provaQuestaoId = provaQuestaoId;
        this.origemId = origemId;
        this.topico = topico;
        this.disciplina = disciplina;
        this.adicionadoEm = agora;
        registrarErro(provaQuestaoId, dia, visivelAPartir);
    }

    public static UUID chave(UUID provaQuestaoId, UUID origemId) {
        return origemId != null ? origemId : provaQuestaoId;
    }

    /** Errou de novo, em qualquer lugar: volta para a caixa 1, mesmo se já tinha saído do caderno. */
    public void registrarErro(UUID provaQuestaoId, LocalDate dia, LocalDate visivelAPartir) {
        aplicar(Leitner.aoErrar(dia));
        this.provaQuestaoId = provaQuestaoId;
        this.erros++;
        this.concluidoEm = null;
        if (visivelAPartir != null && (this.visivelAPartir == null || visivelAPartir.isAfter(this.visivelAPartir))) {
            this.visivelAPartir = visivelAPartir;
        }
        if (this.visivelAPartir != null && proximaRevisao.isBefore(this.visivelAPartir)) {
            this.proximaRevisao = this.visivelAPartir;
        }
    }

    public boolean paraRevisar(LocalDate hoje) {
        return concluidoEm == null && proximaRevisao != null && !proximaRevisao.isAfter(hoje) && visivel(hoje);
    }

    public boolean visivel(LocalDate hoje) {
        return visivelAPartir == null || !visivelAPartir.isAfter(hoje);
    }

    /** @return se acertou */
    public boolean revisar(boolean acertou, LocalDate hoje, Instant agora) {
        aplicar(acertou ? Leitner.aoAcertar(caixa, acertosSeguidos, hoje) : Leitner.aoErrar(hoje));
        revisoes++;
        if (!acertou) {
            erros++;
        }
        ultimaRevisaoEm = agora;
        if (proximaRevisao == null) {
            concluidoEm = agora;
        }
        return acertou;
    }

    /** A questão da prova sumiu; outra com a mesma origem passa a ser mostrada. */
    public void trocarQuestao(UUID provaQuestaoId) {
        this.provaQuestaoId = provaQuestaoId;
    }

    private void aplicar(Leitner.Agenda agenda) {
        this.caixa = agenda.caixa();
        this.acertosSeguidos = agenda.acertosSeguidos();
        this.proximaRevisao = agenda.proximaRevisao();
    }
}
