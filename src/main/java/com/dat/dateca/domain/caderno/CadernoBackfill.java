package com.dat.dateca.domain.caderno;

import com.dat.dateca.domain.desempenho.DesempenhoQuestao;
import com.dat.dateca.domain.desempenho.DesempenhoQuestaoRepository;
import com.dat.dateca.domain.desempenho.FonteDesempenho;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.infra.job.ExecucaoUnica;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Monta o caderno com as respostas gravadas antes dele existir. Para cada aluno e questão vale a resposta mais
 * recente: se ela foi um erro e a questão ainda não está no caderno, entra na caixa 1 com revisão no dia seguinte
 * ao erro (as antigas já vencem hoje). Roda uma vez (ver {@link ExecucaoUnica}).
 */
@Component
@Order(2)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "dateca.caderno.backfill.enabled", havingValue = "true", matchIfMissing = true)
class CadernoBackfill implements ApplicationRunner {

    static final String NOME = "backfill-caderno-erros-v1";
    private static final int TAMANHO_PAGINA = 500;
    private static final Logger log = LoggerFactory.getLogger(CadernoBackfill.class);

    private final ExecucaoUnica execucaoUnica;
    private final DesempenhoQuestaoRepository desempenho;
    private final CadernoItemRepository itens;
    private final ProvaQuestaoRepository provaQuestoes;
    private final CadernoService cadernoService;
    private final TransactionTemplate transacao;
    private final Clock clock;

    @Override
    public void run(ApplicationArguments args) {
        execucaoUnica.executar(NOME, () -> transacao.executeWithoutResult(s -> preencher()));
    }

    void preencher() {
        Map<String, DesempenhoQuestao> ultimaPorQuestao = new LinkedHashMap<>();
        Page<DesempenhoQuestao> pagina;
        int numero = 0;
        do {
            pagina = desempenho.findByFonteNot(FonteDesempenho.REVISAO,
                    PageRequest.of(numero++, TAMANHO_PAGINA, Sort.by("respondidoEm", "id")));
            for (DesempenhoQuestao linha : pagina) {
                ultimaPorQuestao.put(linha.getStudentId() + ":" + CadernoItem.chave(linha.getProvaQuestaoId(),
                        linha.getOrigemId()), linha);
            }
        } while (pagina.hasNext());

        int criados = 0;
        for (DesempenhoQuestao linha : ultimaPorQuestao.values()) {
            UUID chave = CadernoItem.chave(linha.getProvaQuestaoId(), linha.getOrigemId());
            if (linha.isAcertou() || itens.findByStudentIdAndChaveQuestao(linha.getStudentId(), chave).isPresent()) {
                continue;
            }
            var questao = provaQuestoes.findById(linha.getProvaQuestaoId());
            if (questao.isEmpty()) {
                continue;
            }
            cadernoService.registrarErro(linha, visivelAPartir(questao.get().getProva()));
            criados++;
        }
        log.info("Backfill do caderno de erros: {} questões lidas, {} itens criados", ultimaPorQuestao.size(), criados);
    }

    private LocalDate visivelAPartir(Prova prova) {
        return prova.isGabaritoDisponivel(clock) || prova.getGabaritoLiberadoEm() == null
                ? null : prova.getGabaritoLiberadoEm().toLocalDate();
    }
}
