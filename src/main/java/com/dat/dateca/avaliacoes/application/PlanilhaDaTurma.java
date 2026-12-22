package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Relatório da turma em CSV para planilha: uma linha por aluno e uma coluna por prova aplicada, da mais antiga para
 * a mais recente, com os acertos de quem entregou e a situação dos demais. Separado por ponto e vírgula, com BOM, para
 * o Excel em português abrir sem importar.
 */
@Service
@RequiredArgsConstructor
public class PlanilhaDaTurma {
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Map<String, String> SITUACOES = Map.of("CONVOCADO", "Pendente", "INICIADO", "Iniciada",
            "AUSENTE", "Ausente", "DISPENSADO", "Dispensado");

    public record Arquivo(String nome, String conteudo) {
    }

    private final AplicacaoTurma aplicacoes;
    private final RegistroAplicacoes registro;
    private final Clock clock;

    @Transactional
    public Arquivo gerar(ContaAutenticada conta, UUID turma) {
        var detalhe = aplicacoes.detalhe(conta, turma);
        var provas = new ArrayList<>(detalhe.aplicacoes());
        java.util.Collections.reverse(provas);

        Map<UUID, String> nomes = new LinkedHashMap<>();
        detalhe.alunos().forEach(a -> nomes.put(a.id(), a.nome()));
        provas.forEach(p -> p.participantes().forEach(a -> nomes.putIfAbsent(a.id(), a.nome())));

        List<String> cabecalho = new ArrayList<>(List.of("Aluno"));
        List<Map<UUID, String>> situacoes = new ArrayList<>();
        List<Map<UUID, Integer>> acertos = new ArrayList<>();
        List<Integer> totais = new ArrayList<>();
        for (var p : provas) {
            cabecalho.add(p.titulo() + (p.versao() > 1 ? " (versão " + p.versao() + ")" : "")
                    + (p.abertura() == null ? "" : " · " + DATA.format(p.abertura())));
            Map<UUID, String> s = new HashMap<>();
            p.participantes().forEach(a -> s.put(a.id(), a.situacao()));
            situacoes.add(s);
            acertos.add(registro.acertos(p.id()));
            totais.add(registro.prova(p.id()).map(x -> x.getQuestoes().size()).orElse(0));
        }
        cabecalho.addAll(List.of("Entregas", "Acertos", "Questões entregues", "Aproveitamento (%)"));

        StringBuilder csv = new StringBuilder("﻿");
        linha(csv, cabecalho);
        nomes.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.comparing(n -> n.toLowerCase(Locale.ROOT))))
                .forEach(aluno -> {
                    List<String> celulas = new ArrayList<>(List.of(aluno.getValue()));
                    int entregas = 0, soma = 0, questoes = 0;
                    for (int i = 0; i < provas.size(); i++) {
                        String situacao = situacoes.get(i).get(aluno.getKey());
                        Integer nota = acertos.get(i).get(aluno.getKey());
                        if (nota != null && situacao != null) {
                            celulas.add(nota + " de " + totais.get(i)); // "7/10" viraria data na planilha
                            entregas++;
                            soma += nota;
                            questoes += totais.get(i);
                        } else {
                            celulas.add(situacao == null ? "Não convocado" : SITUACOES.getOrDefault(situacao, situacao));
                        }
                    }
                    celulas.add(String.valueOf(entregas));
                    celulas.add(String.valueOf(soma));
                    celulas.add(String.valueOf(questoes));
                    celulas.add(questoes == 0 ? "" : String.format(Locale.of("pt", "BR"), "%.1f", soma * 100.0 / questoes));
                    linha(csv, celulas);
                });
        return new Arquivo("turma-" + slug(detalhe.turma().nome()) + "-" + LocalDate.now(clock) + ".csv", csv.toString());
    }

    private static void linha(StringBuilder csv, List<String> celulas) {
        for (int i = 0; i < celulas.size(); i++) {
            if (i > 0) csv.append(';');
            csv.append(celula(celulas.get(i)));
        }
        csv.append("\r\n");
    }

    /** Aspas quando preciso e um apóstrofo antes de =, +, - e @, para a planilha não executar o texto como fórmula. */
    static String celula(String valor) {
        String v = valor == null ? "" : valor;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static String slug(String nome) {
        String s = Normalizer.normalize(nome == null ? "" : nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return s.isEmpty() ? "turma" : s;
    }
}
