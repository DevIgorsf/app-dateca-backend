package com.dat.dateca.domain.simulado;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "simulado_questao")
@Getter
@NoArgsConstructor
public class SimuladoQuestao {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "simulado_id", nullable = false)
    private Simulado simulado;

    /** Sem chave estrangeira: editar a prova recria as questões, e a questão some do simulado. */
    @Column(name = "prova_questao_id", nullable = false)
    private UUID provaQuestaoId;

    private int ordem;

    /** Rascunho enquanto o simulado está aberto; resposta final depois. */
    @Column(name = "resposta_escolhida")
    private Character respostaEscolhida;

    private Boolean acertou;

    SimuladoQuestao(Simulado simulado, UUID provaQuestaoId, int ordem) {
        this.simulado = simulado;
        this.provaQuestaoId = provaQuestaoId;
        this.ordem = ordem;
    }

    void marcar(Character letra) {
        this.respostaEscolhida = letra;
    }

    boolean corrigir(Character correta) {
        this.acertou = respostaEscolhida != null && correta != null
                && Character.toUpperCase(respostaEscolhida) == Character.toUpperCase(correta);
        return acertou;
    }
}
