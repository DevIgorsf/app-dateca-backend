package com.dat.dateca.avisos.domain;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * O que um destinatário escolheu não receber. Sem escolha, recebe tudo do seu público. As categorias obrigatórias
 * nunca são silenciadas.
 */
public record Preferencias(Categoria.Publico publico, Set<Categoria> silenciadas) {

    public record Item(Categoria categoria, boolean ligada) {}

    public Preferencias {
        var copia = EnumSet.noneOf(Categoria.class);
        for (Categoria c : silenciadas) if (c.publico() == publico && c.opcional()) copia.add(c);
        silenciadas = Set.copyOf(copia);
    }

    public static Preferencias de(Destinatario destinatario, Set<Categoria> silenciadas) {
        return new Preferencias(destinatario.publico(), silenciadas);
    }

    public boolean recebe(Categoria categoria) {
        return !silenciadas.contains(categoria);
    }

    /** Categorias do público, na ordem da declaração, com a escolha atual. */
    public List<Item> itens() {
        return Categoria.doPublico(publico).stream().map(c -> new Item(c, recebe(c))).toList();
    }

    /** @throws AvisoInvalido se a categoria for de outro público ou obrigatória */
    public Preferencias alterar(Categoria categoria, boolean ligada) {
        if (categoria.publico() != publico)
            throw new AvisoInvalido("Esse tipo de aviso não é enviado para a sua conta.");
        if (!categoria.opcional() && !ligada)
            throw new AvisoInvalido("Esse aviso é obrigatório: ele avisa de algo que tem prazo.");
        var novas = silenciadas.isEmpty() ? EnumSet.noneOf(Categoria.class) : EnumSet.copyOf(silenciadas);
        if (ligada) novas.remove(categoria);
        else novas.add(categoria);
        return new Preferencias(publico, novas);
    }
}
