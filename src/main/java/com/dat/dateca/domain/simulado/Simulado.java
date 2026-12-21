package com.dat.dateca.domain.simulado;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import com.dat.dateca.domain.prova.PrazoResposta;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Simulado de treino montado com questões de provas já publicadas. Não gera submissão de prova, então não entra
 * em nenhum ranking, e pode ser refeito quantas vezes o aluno quiser.
 */
@Entity
@Table(name = "simulado", indexes = {
        @Index(name = "idx_simulado_student_criado", columnList = "student_id, criado_em"),
        @Index(name = "idx_simulado_pendente", columnList = "finalizado_em, prazo")
})
@Getter
@NoArgsConstructor
public class Simulado {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    private String disciplina;

    /** Filtro dos simulados criados antes da separação entre especialidade e assunto. */
    private String topico;

    private String especialidade;

    private String assunto;

    private String banca;

    private Integer ano;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, columnDefinition = "VARCHAR(20)")
    private FiltroSimulado.Situacao situacao;

    @Column(name = "duracao_minutos")
    private Integer duracaoMinutos;

    @Column(name = "criado_em", nullable = false, columnDefinition = "DATETIME(6)")
    private Instant criadoEm;

    @Column(name = "prazo", columnDefinition = "DATETIME(6)")
    private Instant prazo;

    @Column(name = "rascunho_salvo_em", columnDefinition = "DATETIME(6)")
    private Instant rascunhoSalvoEm;

    @Column(name = "finalizado_em", columnDefinition = "DATETIME(6)")
    private Instant finalizadoEm;

    @Column(name = "envio_automatico", nullable = false)
    private boolean envioAutomatico;

    private Integer acertos;

    @Column(name = "total_questoes")
    private Integer totalQuestoes;

    /** Simulado de onde vieram as questões, quando este é uma nova tentativa. */
    @Column(name = "refeito_de")
    private UUID refeitoDe;

    @OneToMany(mappedBy = "simulado", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("ordem ASC")
    private List<SimuladoQuestao> questoes = new ArrayList<>();

    public Simulado(UUID studentId, FiltroSimulado filtro, Integer duracaoMinutos, List<UUID> provaQuestaoIds,
                    Instant agora) {
        this.studentId = studentId;
        this.disciplina = filtro.disciplina();
        this.especialidade = filtro.especialidade();
        this.assunto = filtro.assunto();
        this.banca = filtro.banca();
        this.ano = filtro.ano();
        this.situacao = filtro.situacao();
        this.duracaoMinutos = duracaoMinutos;
        this.criadoEm = agora;
        this.prazo = PrazoResposta.calcular(agora, duracaoMinutos, null).limite();
        int ordem = 0;
        for (UUID provaQuestaoId : provaQuestaoIds) {
            questoes.add(new SimuladoQuestao(this, provaQuestaoId, ordem++));
        }
    }

    /** Nova tentativa com as questões informadas, a mesma duração e os mesmos filtros. */
    public Simulado refazer(List<UUID> provaQuestaoIds, Instant agora) {
        var novo = new Simulado(studentId, filtro(), duracaoMinutos, provaQuestaoIds, agora);
        novo.topico = topico;
        novo.refeitoDe = id;
        return novo;
    }

    private FiltroSimulado filtro() {
        return new FiltroSimulado(disciplina, especialidade, assunto, banca, ano, situacao);
    }

    public List<String> filtros() {
        return filtro().rotulos(topico);
    }

    public PrazoResposta prazoResposta() {
        return new PrazoResposta(prazo);
    }

    public boolean isFinalizado() {
        return finalizadoEm != null;
    }

    public void salvarRascunho(Map<UUID, Character> respostas, Instant agora) {
        questoes.forEach(q -> q.marcar(respostas.get(q.getProvaQuestaoId())));
        rascunhoSalvoEm = agora;
    }

    /**
     * @param corretas gabarito das questões que ainda existem; as que sumiram (prova editada ou excluída) ficam
     *                 fora do total
     */
    public void finalizar(Map<UUID, Character> corretas, Instant agora, boolean automatico) {
        int total = 0;
        int certas = 0;
        for (SimuladoQuestao questao : questoes) {
            if (!corretas.containsKey(questao.getProvaQuestaoId())) {
                continue;
            }
            total++;
            if (questao.corrigir(corretas.get(questao.getProvaQuestaoId()))) {
                certas++;
            }
        }
        this.totalQuestoes = total;
        this.acertos = certas;
        this.finalizadoEm = agora;
        this.envioAutomatico = automatico;
    }
}
