package com.dat.dateca.domain.prova;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Início de uma prova por um aluno. Guarda o prazo calculado no servidor e as respostas salvas durante a prova
 * (rascunho), que são enviadas automaticamente quando o tempo acaba.
 */
@Entity
@Table(name = "prova_tentativa",
        uniqueConstraints = @UniqueConstraint(name = "uq_prova_tentativa_aluno", columnNames = {"prova_id", "student_id"}),
        indexes = @Index(name = "idx_prova_tentativa_pendente", columnList = "finalizada_em, prazo"))
@Getter
@NoArgsConstructor
public class ProvaTentativa {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "prova_id", nullable = false)
    private UUID provaId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "iniciado_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant iniciadoEm;

    /** Fim do tempo, sem a tolerância. Nulo quando a prova não tem duração. */
    @Column(name = "prazo", columnDefinition = "DATETIME(6)")
    private Instant prazo;

    @ElementCollection
    @CollectionTable(name = "prova_tentativa_resposta", joinColumns = @JoinColumn(name = "tentativa_id"))
    private List<ProvaResposta> rascunho = new ArrayList<>();

    @Column(name = "rascunho_salvo_em", columnDefinition = "DATETIME(6)")
    private Instant rascunhoSalvoEm;

    @Column(name = "finalizada_em", columnDefinition = "DATETIME(6)")
    private Instant finalizadaEm;

    /** A prova foi enviada pelo servidor com o rascunho, depois do fim do tempo. */
    @Column(name = "envio_automatico", nullable = false)
    private boolean envioAutomatico;

    public ProvaTentativa(Prova prova, UUID studentId, Instant iniciadoEm) {
        this.provaId = prova.getId();
        this.studentId = studentId;
        this.iniciadoEm = iniciadoEm;
        this.prazo = PrazoResposta.calcular(iniciadoEm, prova.getDuracaoMinutos(), prova.fimDoPeriodo()).limite();
    }

    public PrazoResposta prazoResposta() {
        return new PrazoResposta(prazo);
    }

    public boolean isFinalizada() {
        return finalizadaEm != null;
    }

    /** Só aceita rascunho de tentativa aberta e dentro do prazo, com a tolerância. */
    public void salvarRascunho(Map<UUID, Character> respostas, Instant agora) {
        if (isFinalizada() || !prazoResposta().aceitaRespostas(agora)) {
            throw new ProvaConflitoException("O tempo desta prova acabou");
        }
        rascunho.clear();
        respostas.forEach((questao, letra) -> rascunho.add(new ProvaResposta(questao, letra)));
        rascunhoSalvoEm = agora;
    }

    public Map<UUID, Character> rascunhoPorQuestao() {
        Map<UUID, Character> respostas = new LinkedHashMap<>();
        rascunho.forEach(r -> respostas.put(r.getProvaQuestaoId(), r.getRespostaEscolhida()));
        return respostas;
    }

    /**
     * Encerra a tentativa uma única vez. O envio pelo aluno exige prazo aberto e o envio automático exige prazo
     * vencido, no mesmo instante usado para decidir a correção.
     */
    public void finalizar(Instant agora, boolean automatico) {
        if (isFinalizada()) {
            throw new ProvaConflitoException("Você já respondeu esta prova");
        }
        if (automatico != prazoResposta().expirado(agora)) {
            throw new IllegalStateException(automatico
                    ? "Envio automático antes do fim do tempo" : "Envio do aluno depois do fim do tempo");
        }
        this.finalizadaEm = agora;
        this.envioAutomatico = automatico;
    }
}
