package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.domain.AvisoInvalido;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.InscricaoPush;
import com.dat.dateca.avisos.domain.MensagemPush;
import com.dat.dateca.avisos.domain.Retencao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Avisos no celular do aluno por Web Push, sem serviço pago: o navegador entrega a mensagem cifrada que o servidor
 * assina com as chaves VAPID. A entrega sai da fila gravada com a notificação, fora da transação de quem avisou.
 */
@Service
@RequiredArgsConstructor
public class AvisosNoCelular {
    /** Aparelhos por aluno; o mais antigo sai quando um novo é inscrito. */
    static final int APARELHOS = 5;
    static final int LOTE = 50;

    private final RegistroInscricoes inscricoes;
    private final RegistroNotificacoes notificacoes;
    private final EntregaPush entrega;
    private final Clock clock;

    public Optional<String> chavePublica() {
        return entrega.chavePublica();
    }

    @Transactional
    public void inscrever(Destinatario.Aluno aluno, InscricaoPush inscricao) {
        if (entrega.chavePublica().isEmpty())
            throw new AvisoInvalido("As notificações no celular não estão disponíveis neste servidor.");
        inscricoes.inscrever(aluno.id(), inscricao, clock.instant());
        inscricoes.limitar(aluno.id(), APARELHOS);
    }

    @Transactional
    public void cancelar(Destinatario.Aluno aluno, String endpoint) {
        if (endpoint != null) inscricoes.cancelar(aluno.id(), endpoint);
    }

    /**
     * Envia o que está na fila. Sem transação: cada lote sai da fila antes do envio, e uma falha de rede perde só aquela
     * mensagem, que continua na central.
     *
     * @return quantas mensagens chegaram a algum aparelho
     */
    public int entregarPendentes() {
        if (entrega.chavePublica().isEmpty()) return 0;
        int entregues = 0;
        List<MensagemPush> lote;
        do {
            lote = notificacoes.retirarPushPendentes(Retencao.pushDesde(clock.instant()), LOTE);
            var aparelhos = new HashMap<UUID, List<InscricaoPush>>();
            for (MensagemPush m : lote) {
                boolean chegou = false;
                for (InscricaoPush i : aparelhos.computeIfAbsent(m.aluno(), inscricoes::doAluno)) {
                    switch (entrega.entregar(i, m)) {
                        case ENTREGUE -> chegou = true;
                        case EXPIRADA -> inscricoes.remover(i.endpoint());
                        case FALHOU -> { }
                    }
                }
                if (chegou) entregues++;
            }
        } while (lote.size() == LOTE);
        return entregues;
    }
}
