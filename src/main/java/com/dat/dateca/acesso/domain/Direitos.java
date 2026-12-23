package com.dat.dateca.acesso.domain;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;

/**
 * Direitos de uma conta: a união do plano gratuito com as concessões vigentes e a vaga numa instituição. Em cada
 * recurso vale o melhor benefício. No empate, a origem é o gratuito, porque a conta teria o acesso mesmo sem a
 * concessão ou a vaga. A vaga dá todos os recursos do público sem limite e os segmentos do contrato. O membro de um
 * grupo recebe os planos em grupo vigentes do titular, como se fossem dele.
 */
public final class Direitos {
    public enum TipoOrigem { GRATUITO, LEGADO, MANUAL, INSTITUICAO, GRUPO }

    /**
     * {@code plano} é zero e {@code instituicao} diz qual é quando a origem é uma vaga. No grupo, {@code concessao} é nula:
     * a liberação é do titular.
     */
    public record Origem(long plano, String nome, TipoOrigem tipo, Long concessao, Instant fim, Long instituicao) {}

    public record DoRecurso(Recurso recurso, Beneficio beneficio, Origem origem) {}

    public record Concedido(Concessao concessao, Plano plano) {}

    /** Vaga de um contrato vigente. {@code fim} é exclusivo. */
    public record Vaga(long instituicao, String nome, Publico publico, Instant fim, Set<Long> segmentos) {
        public Vaga {
            segmentos = segmentos == null ? Set.of() : Set.copyOf(segmentos);
        }
    }

    private record Fonte(Origem origem, Function<Recurso, Beneficio> beneficio, Set<Long> segmentos) {}

    private final List<DoRecurso> recursos;
    private final Map<Long, List<Origem>> segmentos;

    private Direitos(List<DoRecurso> recursos, Map<Long, List<Origem>> segmentos) {
        this.recursos = recursos;
        this.segmentos = segmentos;
    }

    public static Direitos de(Plano gratuito, List<Concedido> concessoes, Instant agora) {
        return de(gratuito, concessoes, null, agora);
    }

    /** @param vaga nula quando a conta não ocupa vaga com contrato vigente */
    public static Direitos de(Plano gratuito, List<Concedido> concessoes, Vaga vaga, Instant agora) {
        return de(gratuito, concessoes, vaga, List.of(), agora);
    }

    /** @param doTitular concessões do titular do grupo de que a conta é membro; só valem as vigentes de plano em grupo */
    public static Direitos de(Plano gratuito, List<Concedido> concessoes, Vaga vaga, List<Concedido> doTitular, Instant agora) {
        if (!gratuito.gratuito()) throw new IllegalArgumentException("A base precisa ser o plano gratuito.");
        var base = new Origem(gratuito.id(), gratuito.nome(), TipoOrigem.GRATUITO, null, null, null);
        var fontes = new ArrayList<Fonte>();
        concessoes.stream().filter(c -> c.concessao().vigente(agora))
                .filter(c -> c.plano().publico() == gratuito.publico())
                .forEach(c -> fontes.add(new Fonte(origem(c), c.plano()::beneficio, c.plano().segmentos())));
        compartilhadas(doTitular, gratuito.publico(), agora).forEach(c -> fontes.add(new Fonte(
                new Origem(c.plano().id(), c.plano().nome(), TipoOrigem.GRUPO, null, c.concessao().fim(), null),
                c.plano()::beneficio, c.plano().segmentos())));
        if (vaga != null && vaga.publico() == gratuito.publico() && agora.isBefore(vaga.fim()))
            fontes.add(new Fonte(new Origem(0, vaga.nome(), TipoOrigem.INSTITUICAO, null, vaga.fim(), vaga.instituicao()),
                    Beneficio::livre, vaga.segmentos()));
        // Entre fontes iguais, a que dura mais explica melhor o acesso. Sem fim vem primeiro.
        fontes.sort(Comparator.comparing((Fonte f) -> f.origem().fim(), Comparator.nullsFirst(Comparator.reverseOrder())));
        var recursos = new ArrayList<DoRecurso>();
        for (Recurso r : Recurso.de(gratuito.publico())) {
            var melhor = new DoRecurso(r, gratuito.beneficio(r), base);
            for (Fonte f : fontes) {
                Beneficio b = f.beneficio().apply(r);
                if (b.melhorQue(melhor.beneficio())) melhor = new DoRecurso(r, b, f.origem());
            }
            recursos.add(melhor);
        }
        var segmentos = new TreeMap<Long, List<Origem>>();
        gratuito.segmentos().forEach(s -> segmentos.computeIfAbsent(s, k -> new ArrayList<>()).add(base));
        for (Fonte f : fontes)
            f.segmentos().forEach(s -> segmentos.computeIfAbsent(s, k -> new ArrayList<>()).add(f.origem()));
        return new Direitos(List.copyOf(recursos), Collections.unmodifiableMap(segmentos));
    }

    /** As concessões do titular que o grupo compartilha agora. */
    public static List<Concedido> compartilhadas(List<Concedido> doTitular, Publico publico, Instant agora) {
        return doTitular.stream().filter(c -> c.plano().grupo() && c.plano().publico() == publico)
                .filter(c -> c.concessao().tipo() == Concessao.Tipo.MANUAL && c.concessao().vigente(agora)).toList();
    }

    private static Origem origem(Concedido c) {
        var tipo = c.concessao().tipo() == Concessao.Tipo.LEGADO ? TipoOrigem.LEGADO : TipoOrigem.MANUAL;
        return new Origem(c.plano().id(), c.plano().nome(), tipo, c.concessao().id(), c.concessao().fim(), null);
    }

    public List<DoRecurso> recursos() {
        return recursos;
    }

    public DoRecurso recurso(Recurso recurso) {
        return recursos.stream().filter(r -> r.recurso() == recurso).findFirst().orElseThrow();
    }

    /** Segmentos do banco e as origens que dão acesso a cada um. */
    public Map<Long, List<Origem>> segmentos() {
        return segmentos;
    }
}
