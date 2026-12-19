package com.dat.dateca.domain.question;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

record Semelhanca(String texto, Set<String> pares) {
    static Semelhanca de(String valor) {
        String texto = Normalizer.normalize(valor, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", " ").strip();
        String[] palavras = texto.split(" ");
        Set<String> pares = new HashSet<>();
        for (int i = 1; i < palavras.length; i++) pares.add(palavras[i-1] + " " + palavras[i]);
        return new Semelhanca(texto, pares);
    }

    // Índice de Dice de pares de palavras. 100 é reservado para textos normalizados idênticos.
    int pontuar(Semelhanca outro) {
        if (texto.equals(outro.texto)) return 100;
        if (pares.size() < 3 || outro.pares.size() < 3) return 0;
        int comuns = 0;
        for (String par : pares) if (outro.pares.contains(par)) comuns++;
        return Math.min(99, Math.round(200f * comuns / (pares.size() + outro.pares.size())));
    }
}
