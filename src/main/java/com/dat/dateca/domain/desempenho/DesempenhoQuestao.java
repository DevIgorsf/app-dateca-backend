package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaQuestao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Resultado de uma questão respondida por um aluno. Uma linha por questão e por resposta (prova,
 * simulado ou revisão), com o tópico copiado no momento da resposta: as estatísticas continuam certas
 * mesmo que a prova seja editada depois (a edição recria as {@link ProvaQuestao} com ids novos).
 * Sem chaves estrangeiras para as tabelas de prova, que são criadas pelo Hibernate e não pelo Flyway.
 */
@Entity
@Table(name = "desempenho_questao",
        uniqueConstraints = @UniqueConstraint(name = "uq_desempenho_referencia_questao",
                columnNames = {"fonte", "referencia_id", "prova_questao_id"}),
        indexes = {
                @Index(name = "idx_desempenho_student_dia", columnList = "student_id, dia"),
                @Index(name = "idx_desempenho_topico_dia", columnList = "topico, dia"),
                @Index(name = "idx_desempenho_prova", columnList = "prova_id")
        })
@Getter
@NoArgsConstructor
public class DesempenhoQuestao {

    public static final String SEM_TOPICO = "Sem tópico";

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "prova_id", nullable = false)
    private UUID provaId;

    @Column(name = "prova_questao_id", nullable = false)
    private UUID provaQuestaoId;

    @Column(name = "origem_id")
    private UUID origemId;

    @Column(nullable = false)
    private String topico;
    private long classificacaoVersao;
    private Long disciplinaId;
    private Long especialidadeId;
    private Long assuntoId;

    void classificar(com.dat.dateca.domain.question.ClassificacaoAtual atual) {
        topico = atual.getTopico();
        disciplina = atual.getDisciplina();
        classificacaoVersao = atual.getVersao();
        disciplinaId = atual.getDisciplinaId();
        especialidadeId = atual.getEspecialidadeId();
        assuntoId = atual.getAssuntoId();
    }

    private String disciplina;

    @Column(nullable = false)
    private boolean acertou;

    public void corrigir(boolean correta) { this.acertou = correta; }

    @Column(nullable = false)
    private boolean respondida;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20)")
    private FonteDesempenho fonte;

    /** Submissão, tentativa de simulado ou revisão que gerou a linha. */
    @Column(name = "referencia_id", nullable = false)
    private UUID referenciaId;

    @Column(name = "respondido_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant respondidoEm;

    /** Dia da resposta no fuso dos alunos, para agrupar por dia e semana sem conversão no banco. */
    @Column(nullable = false)
    private LocalDate dia;

    public DesempenhoQuestao(UUID studentId, ProvaQuestao questao, Character escolhida, FonteDesempenho fonte,
                             UUID referenciaId, Instant respondidoEm, ZoneId fuso) {
        Prova prova = questao.getProva();
        this.studentId = studentId;
        this.provaId = prova.getId();
        this.provaQuestaoId = questao.getId();
        this.origemId = questao.getOrigem() != null ? questao.getOrigem().getId() : null;
        this.topico = topicoDe(questao);
        this.disciplina = limpar(prova.getDisciplina());
        this.acertou = questao.acertou(escolhida);
        this.respondida = escolhida != null;
        this.fonte = fonte;
        this.referenciaId = referenciaId;
        this.respondidoEm = respondidoEm;
        this.dia = respondidoEm.atZone(fuso).toLocalDate();
    }

    /** Tópico da questão importada; senão a disciplina da prova; senão {@value #SEM_TOPICO}. */
    public static String topicoDe(ProvaQuestao questao) {
        String topico = questao.getOrigem() != null ? limpar(questao.getOrigem().getTopic()) : null;
        if (topico == null) {
            topico = limpar(questao.getProva().getDisciplina());
        }
        return topico != null ? topico : SEM_TOPICO;
    }

    private static String limpar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.strip().replaceAll("\\s+", " ");
        if (limpo.isEmpty()) {
            return null;
        }
        return limpo.length() > 255 ? limpo.substring(0, 255) : limpo;
    }
}
