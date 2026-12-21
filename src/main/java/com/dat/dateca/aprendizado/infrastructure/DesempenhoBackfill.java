package com.dat.dateca.aprendizado.infrastructure;

import com.dat.dateca.avaliacoes.contracts.EntregasDeProva;
import com.dat.dateca.domain.desempenho.DesempenhoService;
import java.util.List;
import java.util.UUID;
import com.dat.dateca.infra.job.ExecucaoUnica;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Preenche {@code desempenho_questao} com as submissões gravadas antes de o registro existir. Roda uma vez
 * (ver {@link ExecucaoUnica}) e é idempotente por submissão. Em Java, e não na migration, porque as tabelas
 * de prova podem ainda não existir quando o Flyway roda e porque o dia da resposta depende do fuso.
 */
@Component
@Order(1) // antes do backfill do caderno, que lê estas linhas
@RequiredArgsConstructor
@ConditionalOnProperty(name = "dateca.desempenho.backfill.enabled", havingValue = "true", matchIfMissing = true)
class DesempenhoBackfill implements ApplicationRunner {

    static final String NOME = "backfill-desempenho-questao-v1";
    private static final int TAMANHO_PAGINA = 200;
    private static final Logger log = LoggerFactory.getLogger(DesempenhoBackfill.class);

    private final ExecucaoUnica execucaoUnica;
    private final EntregasDeProva entregas;
    private final DesempenhoService desempenhoService;
    private final EntityManager entityManager;

    @Override
    public void run(ApplicationArguments args) {
        execucaoUnica.executar(NOME, this::preencher);
    }

    void preencher() {
        int submissoes = 0;
        int linhas = 0;
        int ignoradas = 0;
        List<UUID> pagina;
        UUID cursor = null;
        while (!(pagina = entregas.depoisDe(cursor, TAMANHO_PAGINA)).isEmpty()) {
            for (UUID id : pagina) {
                int gravadas = entregas.entrega(id).map(desempenhoService::registrarEntrega).orElse(0);
                submissoes++;
                linhas += gravadas;
                if (gravadas == 0) {
                    ignoradas++;
                }
            }
            cursor = pagina.getLast();
            entityManager.flush();
            entityManager.clear();
        }
        log.info("Backfill de desempenho: {} submissões lidas, {} linhas gravadas, {} submissões sem linhas "
                + "(já registradas ou de provas editadas depois da resposta)", submissoes, linhas, ignoradas);
    }
}
