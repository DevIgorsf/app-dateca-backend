package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.simulado.FiltroSimulado.Situacao;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Regras puras de montagem do simulado. */
final class Simulados {

    static final int MAXIMO_QUESTOES = 100;
    static final int DURACAO_MAXIMA_MINUTOS = 300;

    /**
     * @param chave   a mesma questão em todas as versões e cópias
     * @param acertou última resposta do aluno; nulo se ele nunca respondeu
     */
    record Candidata(UUID id, UUID chave, String disciplina, String especialidade, String assunto, String banca,
                     Integer ano, Boolean acertou) {
        Situacao situacao() {
            if (acertou == null) return Situacao.NAO_RESPONDIDAS;
            return acertou ? null : Situacao.ERRADAS;
        }
    }

    private Simulados() {
    }

    static boolean combina(Candidata q, FiltroSimulado f) {
        return igual(f.disciplina(), q.disciplina()) && igual(f.especialidade(), q.especialidade())
                && igual(f.assunto(), q.assunto()) && igual(f.banca(), q.banca())
                && (f.ano() == null || f.ano().equals(q.ano()))
                && (f.situacao() == null || f.situacao() == q.situacao());
    }

    /** A banca é digitada em cada importação e pode variar em maiúsculas. */
    private static boolean igual(String filtro, String valor) {
        return filtro == null || filtro.equalsIgnoreCase(valor);
    }

    static List<Candidata> filtrar(List<Candidata> banco, FiltroSimulado filtro) {
        return banco.stream().filter(q -> combina(q, filtro)).toList();
    }

    /** Sorteia até {@code quantidade} questões. A mesma questão não se repete. */
    static List<UUID> sortear(List<Candidata> candidatas, int quantidade, Random random) {
        List<Candidata> ordem = new ArrayList<>(candidatas);
        Collections.shuffle(ordem, random);
        Set<UUID> usadas = new HashSet<>();
        return ordem.stream().filter(q -> usadas.add(q.chave())).limit(quantidade).map(Candidata::id).toList();
    }

    /**
     * Cada lista considera os outros filtros, para nenhuma opção levar a zero questões. A disciplina ignora a
     * especialidade e o assunto, e a especialidade ignora o assunto, porque trocar a primeira desfaz as seguintes.
     */
    static SimuladoOpcoesDTO opcoes(List<Candidata> banco, FiltroSimulado f) {
        var disciplinas = new FiltroSimulado(null, null, null, f.banca(), f.ano(), f.situacao());
        var especialidades = new FiltroSimulado(f.disciplina(), null, null, f.banca(), f.ano(), f.situacao());
        var assuntos = new FiltroSimulado(f.disciplina(), f.especialidade(), null, f.banca(), f.ano(), f.situacao());
        var bancas = new FiltroSimulado(f.disciplina(), f.especialidade(), f.assunto(), null, f.ano(), f.situacao());
        var anos = new FiltroSimulado(f.disciplina(), f.especialidade(), f.assunto(), f.banca(), null, f.situacao());
        var situacoes = new FiltroSimulado(f.disciplina(), f.especialidade(), f.assunto(), f.banca(), f.ano(), null);
        return new SimuladoOpcoesDTO(distintas(banco), distintas(filtrar(banco, f)),
                contar(filtrar(banco, disciplinas), Candidata::disciplina),
                contar(filtrar(banco, especialidades), Candidata::especialidade),
                contar(filtrar(banco, assuntos), Candidata::assunto),
                contar(filtrar(banco, bancas), Candidata::banca),
                contar(filtrar(banco, anos), q -> q.ano() == null ? null : q.ano().toString()).stream()
                        .sorted(Comparator.comparing(SimuladoOpcoesDTO.Opcao::nome).reversed()).toList(),
                contar(filtrar(banco, situacoes), q -> q.situacao() == null ? null : q.situacao().name()));
    }

    private static long distintas(List<Candidata> questoes) {
        return questoes.stream().map(Candidata::chave).distinct().count();
    }

    private static List<SimuladoOpcoesDTO.Opcao> contar(List<Candidata> questoes, Function<Candidata, String> campo) {
        return questoes.stream().filter(q -> campo.apply(q) != null)
                .collect(Collectors.groupingBy(campo, () -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER), Collectors.toList()))
                .entrySet().stream().map(e -> new SimuladoOpcoesDTO.Opcao(e.getKey(), distintas(e.getValue()))).toList();
    }
}
