package com.dat.dateca.acesso.domain;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Plano de um público. O gratuito é a base de toda conta do público e não pode ser desativado. Os demais são
 * liberados manualmente pela administração enquanto não há pagamento. Um plano em grupo de aluno é compartilhado pelo
 * titular da liberação com até {@link Grupo#PESSOAS} pessoas no total.
 */
public record Plano(long id, Publico publico, String nome, String descricao, boolean gratuito, boolean ativo,
                    boolean piloto, boolean grupo, long revisao, Map<Recurso, Beneficio> beneficios, Set<Long> segmentos) {
    public Plano {
        nome = nome == null ? "" : nome.strip();
        descricao = descricao == null ? "" : descricao.strip();
        if (nome.isEmpty() || nome.length() > 80) throw new ConflitoDeAcesso("Informe um nome com até 80 caracteres.");
        if (descricao.length() > 300) throw new ConflitoDeAcesso("A descrição tem no máximo 300 caracteres.");
        var completos = new EnumMap<Recurso, Beneficio>(Recurso.class);
        for (Recurso r : Recurso.de(publico)) {
            Beneficio b = beneficios == null ? null : beneficios.get(r);
            completos.put(r, b == null ? new Beneficio(r, Modo.BLOQUEADO, null) : b);
        }
        beneficios = Collections.unmodifiableMap(completos);
        segmentos = segmentos == null ? Set.of() : Set.copyOf(segmentos);
        if (gratuito && !ativo) throw new ConflitoDeAcesso("O plano gratuito é a base das contas e não pode ser desativado.");
        if (piloto && (gratuito || publico != Publico.ALUNO))
            throw new ConflitoDeAcesso("Só um plano de aluno liberado manualmente pode ser do piloto.");
        if (grupo && (gratuito || publico != Publico.ALUNO))
            throw new ConflitoDeAcesso("Só um plano de aluno liberado manualmente pode ser em grupo.");
    }

    /** Novo plano, com os benefícios e segmentos do gratuito como ponto de partida. */
    public static Plano novo(String nome, String descricao, Plano gratuito) {
        return new Plano(0, gratuito.publico(), nome, descricao, false, true, false, false, 0, gratuito.beneficios(), gratuito.segmentos());
    }

    public Plano editar(String nome, String descricao, boolean ativo, boolean piloto, boolean grupo, Collection<Beneficio> beneficios,
                        Set<Long> segmentos, long revisaoVista) {
        if (revisaoVista != revisao)
            throw new ConflitoDeAcesso("O plano mudou depois que a página foi aberta. Atualize a lista e confira antes de salvar.");
        var porRecurso = new EnumMap<Recurso, Beneficio>(Recurso.class);
        for (Beneficio b : beneficios) {
            if (b.recurso().publico() != publico)
                throw new ConflitoDeAcesso(b.recurso().rotulo() + " não faz parte dos planos deste público.");
            if (porRecurso.put(b.recurso(), b) != null) throw new ConflitoDeAcesso(b.recurso().rotulo() + " aparece duas vezes.");
        }
        if (!porRecurso.keySet().containsAll(Recurso.de(publico))) throw new ConflitoDeAcesso("Informe o modo de todos os recursos.");
        return new Plano(id, publico, nome, descricao, gratuito, ativo, piloto, grupo, revisao + 1, porRecurso, segmentos);
    }

    public Beneficio beneficio(Recurso recurso) {
        return beneficios.get(recurso);
    }

    /** Texto do histórico. Os segmentos aparecem pelo nome. */
    public String resumo(Map<Long, String> nomes) {
        String lista = segmentos.stream().map(s -> nomes.getOrDefault(s, "#" + s)).sorted().collect(Collectors.joining(", "));
        return nome + " · " + (ativo ? "ativo" : "inativo") + (piloto ? " · piloto" : "") + (grupo ? " · em grupo" : "") + " · "
                + beneficios.values().stream().map(Beneficio::resumo).collect(Collectors.joining("; "))
                + " · Segmentos: " + (lista.isEmpty() ? "nenhum" : lista);
    }
}
