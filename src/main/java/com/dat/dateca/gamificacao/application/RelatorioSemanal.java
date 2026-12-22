package com.dat.dateca.gamificacao.application;

import com.dat.dateca.academico.contracts.InstituicoesDasTurmas;
import com.dat.dateca.comunicacao.contracts.Email;
import com.dat.dateca.comunicacao.contracts.EntregaEmail;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Relatório semanal por e-mail para os gestores das instituições com contrato vigente: o placar das turmas na semana
 * que terminou. Sai a partir de segunda às {@link #HORA} de Brasília, uma vez por gestor, instituição e semana, mesmo
 * com várias instâncias da API. Um envio que falha é tentado de novo na rodada seguinte.
 */
@Service
@RequiredArgsConstructor
public class RelatorioSemanal {
    static final LocalTime HORA = LocalTime.of(7, 0);
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final Logger AUDITORIA = LoggerFactory.getLogger("dateca.audit");

    private final InstituicoesDasTurmas instituicoes;
    private final PlacarDasTurmas placares;
    private final EntregaEmail correio;
    private final UmaVez execucao;
    private final Clock clock;

    @Value("${DATECA_ADMIN_URL:http://localhost:4201}")
    private String painel;

    /** @return quantos e-mails saíram agora */
    public int enviarSemanaPassada() {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDate estaSegunda = PlacarDasTurmas.inicioDaSemana(agora.toLocalDate());
        if (agora.isBefore(estaSegunda.atTime(HORA))) return 0;
        LocalDate segunda = estaSegunda.minusWeeks(1);
        Map<Long, PlacarDasTurmas.Placar> porInstituicao = new HashMap<>();
        int enviados = 0;
        for (var gestor : instituicoes.gestoresComContratoVigente()) {
            String chave = "relatorio-semanal:" + segunda + ":" + gestor.instituicao() + ":" + gestor.conta();
            try {
                boolean enviou = execucao.executar(chave, () -> {
                    var placar = porInstituicao.computeIfAbsent(gestor.instituicao(),
                            id -> placares.daSemana(id, gestor.nomeDaInstituicao(), segunda));
                    correio.enviar(new Email(gestor.email(), assunto(placar), corpo(gestor.nome(), placar)));
                });
                if (enviou) enviados++;
            } catch (RuntimeException e) {
                AUDITORIA.warn("event=weekly_report_delivery_failed institution={}", gestor.instituicao());
            }
        }
        return enviados;
    }

    static String assunto(PlacarDasTurmas.Placar placar) {
        return "DATECA • Semana das turmas de " + placar.nome() + " (" + DIA.format(placar.inicio()) + " a "
                + DIA.format(placar.fim()) + ")";
    }

    String corpo(String nome, PlacarDasTurmas.Placar placar) {
        var texto = new StringBuilder();
        texto.append("Olá, ").append(nome == null || nome.isBlank() ? "gestor" : nome.strip()).append(".\n\n");
        texto.append("Placar das turmas de ").append(placar.nome()).append(" na semana de ")
                .append(DIA.format(placar.inicio())).append(" a ").append(DIA.format(placar.fim()))
                .append(", pelos pontos por aluno:\n\n");
        if (placar.turmas().isEmpty()) {
            texto.append("Nenhuma turma ativa na instituição.\n");
        }
        for (var t : placar.turmas()) {
            texto.append(t.posicao()).append("º ").append(t.nome()).append(" (").append(t.professor()).append("): ")
                    .append(String.format(Locale.forLanguageTag("pt-BR"), "%.1f", t.pontosPorAluno()))
                    .append(" pontos por aluno\n   ")
                    .append(t.ativos()).append(" de ").append(t.alunos()).append(t.alunos() == 1 ? " aluno estudou" : " alunos estudaram")
                    .append(" · ").append(t.respondidas()).append(t.respondidas() == 1 ? " questão" : " questões");
            if (t.taxaAcerto() != null) {
                texto.append(", ").append(String.format(Locale.forLanguageTag("pt-BR"), "%.1f", t.taxaAcerto()))
                        .append("% de acerto");
            }
            texto.append(" · meta da turma ").append(t.metaBatida() ? "batida" : t.respondidas() + " de " + t.meta())
                    .append("\n");
        }
        texto.append("\nO placar da semana atual fica no painel, em Minha instituição: ").append(painel)
                .append("/admin/minha-instituicao\n");
        texto.append("Você recebe este e-mail por gerir a instituição no DATECA.");
        return texto.toString();
    }
}
