package com.dat.dateca.acesso.domain;

import java.time.Instant;
import java.util.*;

/**
 * Direitos de uma conta: a união do plano gratuito com as concessões vigentes. Em cada recurso vale o melhor
 * benefício. No empate, a origem é o gratuito, porque a conta teria o acesso mesmo sem a concessão.
 */
public final class Direitos {
    public enum TipoOrigem { GRATUITO, LEGADO, MANUAL }

    public record Origem(long plano, String nome, TipoOrigem tipo, Long concessao, Instant fim) {}

    public record DoRecurso(Recurso recurso, Beneficio beneficio, Origem origem) {}

    public record Concedido(Concessao concessao, Plano plano) {}

    private final List<DoRecurso> recursos;
    private final Map<Long, List<Origem>> segmentos;

    private Direitos(List<DoRecurso> recursos, Map<Long, List<Origem>> segmentos) {
        this.recursos = recursos;
        this.segmentos = segmentos;
    }

    public static Direitos de(Plano gratuito, List<Concedido> concessoes, Instant agora) {
        if (!gratuito.gratuito()) throw new IllegalArgumentException("A base precisa ser o plano gratuito.");
        var base = new Origem(gratuito.id(), gratuito.nome(), TipoOrigem.GRATUITO, null, null);
        var vigentes = concessoes.stream().filter(c -> c.concessao().vigente(agora))
                .filter(c -> c.plano().publico() == gratuito.publico())
                // Entre concessões iguais, a que dura mais explica melhor o acesso. Sem fim vem primeiro.
                .sorted(Comparator.comparing((Concedido c) -> c.concessao().fim(), Comparator.nullsFirst(Comparator.reverseOrder())))
                .toList();
        var recursos = new ArrayList<DoRecurso>();
        for (Recurso r : Recurso.de(gratuito.publico())) {
            var melhor = new DoRecurso(r, gratuito.beneficio(r), base);
            for (Concedido c : vigentes) {
                Beneficio b = c.plano().beneficio(r);
                if (b.melhorQue(melhor.beneficio())) melhor = new DoRecurso(r, b, origem(c));
            }
            recursos.add(melhor);
        }
        var segmentos = new TreeMap<Long, List<Origem>>();
        gratuito.segmentos().forEach(s -> segmentos.computeIfAbsent(s, k -> new ArrayList<>()).add(base));
        for (Concedido c : vigentes)
            c.plano().segmentos().forEach(s -> segmentos.computeIfAbsent(s, k -> new ArrayList<>()).add(origem(c)));
        return new Direitos(List.copyOf(recursos), Collections.unmodifiableMap(segmentos));
    }

    private static Origem origem(Concedido c) {
        var tipo = c.concessao().tipo() == Concessao.Tipo.LEGADO ? TipoOrigem.LEGADO : TipoOrigem.MANUAL;
        return new Origem(c.plano().id(), c.plano().nome(), tipo, c.concessao().id(), c.concessao().fim());
    }

    public List<DoRecurso> recursos() {
        return recursos;
    }

    public DoRecurso recurso(Recurso recurso) {
        return recursos.stream().filter(r -> r.recurso() == recurso).findFirst().orElseThrow();
    }

    /** Segmentos do banco e os planos que dão acesso a cada um. */
    public Map<Long, List<Origem>> segmentos() {
        return segmentos;
    }
}
