package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.avaliacoes.application.RegistroCobertura.Conferencia;
import com.dat.dateca.avaliacoes.application.RegistroCobertura.Meta;
import com.dat.dateca.avaliacoes.application.RegistroCobertura.Questao;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Cobertura do banco oficial para o piloto: questões por área, banca e ano, comparadas com a meta de cada área, e
 * quantas têm gabarito conferido, classificação e comentário. Cópias da mesma questão contam uma vez.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CoberturaDoBanco {
    static final int AREAS_MAXIMAS = 30;
    public static final int META_MAXIMA = 100_000;

    private final RegistroCobertura registro;
    private final Clock clock;

    public record Indicadores(long total, long conferidas, long classificadas, long comentadas) {}

    public record Area(String area, Integer meta, Indicadores questoes, long faltam) {}

    public record Ano(Integer ano, long total) {}

    public record Banca(String banca, long total, List<Ano> anos) {}

    public record Cobertura(Instant calculadaEm, long segmento, Indicadores total, long semArea, List<Area> areas,
                            List<Banca> bancas) {}

    public record Estado(boolean conferido, Long autor, Instant em) {}

    @Transactional(readOnly = true)
    public Cobertura cobertura(long segmento) {
        var questoes = unir(registro.questoes(segmento));
        var porArea = questoes.stream().filter(q -> q.area() != null)
                .collect(Collectors.groupingBy(q -> chave(q.area()), LinkedHashMap::new, Collectors.toList()));
        var areas = new ArrayList<Area>();
        for (Meta m : registro.metas()) {
            var lista = porArea.remove(chave(m.area()));
            var ind = indicadores(lista == null ? List.of() : lista);
            areas.add(new Area(m.area(), m.minimo(), ind, Math.max(0, m.minimo() - ind.total())));
        }
        // Áreas fora das metas aparecem depois, sem meta, para não sumirem da conta.
        porArea.values().stream().sorted(Comparator.comparing(l -> l.getFirst().area()))
                .forEach(l -> areas.add(new Area(l.getFirst().area(), null, indicadores(l), 0)));
        var bancas = questoes.stream().collect(Collectors.groupingBy(q -> q.banca() == null ? "" : q.banca().strip()))
                .entrySet().stream().map(b -> new Banca(b.getKey().isEmpty() ? null : b.getKey(), b.getValue().size(),
                        b.getValue().stream().collect(Collectors.groupingBy(q -> Optional.ofNullable(q.ano()), Collectors.counting()))
                                .entrySet().stream().map(a -> new Ano(a.getKey().orElse(null), a.getValue()))
                                .sorted(Comparator.comparing(Ano::ano, Comparator.nullsLast(Comparator.reverseOrder()))).toList()))
                .sorted(Comparator.comparing(Banca::total).reversed().thenComparing(Banca::banca, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        return new Cobertura(clock.instant(), segmento, indicadores(questoes),
                questoes.stream().filter(q -> q.area() == null).count(), areas, bancas);
    }

    public List<Meta> metas(List<Meta> metas) {
        if (metas.isEmpty() || metas.size() > AREAS_MAXIMAS)
            throw new ProvaConflitoException("Informe de 1 a " + AREAS_MAXIMAS + " áreas.");
        var vistas = new HashSet<String>();
        var limpas = new ArrayList<Meta>();
        for (Meta m : metas) {
            String area = m.area() == null ? "" : m.area().strip();
            if (area.isEmpty() || area.length() > 100) throw new ProvaConflitoException("Informe o nome de cada área, com até 100 caracteres.");
            if (m.minimo() < 0 || m.minimo() > META_MAXIMA) throw new ProvaConflitoException(area + ": a meta vai de 0 a " + META_MAXIMA + ".");
            if (!vistas.add(chave(area))) throw new ProvaConflitoException(area + " aparece duas vezes.");
            limpas.add(new Meta(area, m.minimo()));
        }
        registro.substituirMetas(limpas);
        return registro.metas();
    }

    @Transactional(readOnly = true)
    public List<Meta> metas() {
        return registro.metas();
    }

    @Transactional(readOnly = true)
    public Estado conferencia(UUID prova) {
        exigirOficial(prova, false);
        return estado(registro.conferencia(prova));
    }

    /** Marca ou desmarca o gabarito da versão atual como conferido com o oficial da banca. */
    public Estado conferir(UUID prova, boolean conferido, long autor) {
        exigirOficial(prova, true);
        if (conferido) registro.conferir(prova, autor);
        else registro.desfazerConferencia(prova);
        return estado(registro.conferencia(prova));
    }

    private void exigirOficial(UUID id, boolean atual) {
        var prova = registro.prova(id).orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada"));
        if (atual && !prova.atual())
            throw new ProvaConflitoException("Esta versão já foi substituída. Confira o gabarito na versão atual.");
    }

    private static Estado estado(Optional<Conferencia> c) {
        return c.map(x -> new Estado(true, x.autor(), x.em())).orElse(new Estado(false, null, null));
    }

    /** Uma questão por chave. Basta uma das cópias ter sido revisada. */
    private static List<Questao> unir(List<Questao> questoes) {
        var porChave = new LinkedHashMap<UUID, Questao>();
        for (Questao q : questoes)
            porChave.merge(q.chave(), q, (a, b) -> new Questao(a.chave(), a.area() != null ? a.area() : b.area(),
                    a.classificada() || b.classificada(), a.banca() != null ? a.banca() : b.banca(),
                    a.ano() != null ? a.ano() : b.ano(), a.comentada() || b.comentada(), a.conferida() || b.conferida()));
        return List.copyOf(porChave.values());
    }

    private static Indicadores indicadores(List<Questao> q) {
        return new Indicadores(q.size(), q.stream().filter(Questao::conferida).count(),
                q.stream().filter(Questao::classificada).count(), q.stream().filter(Questao::comentada).count());
    }

    /** Compara áreas sem diferenciar maiúsculas e acentos, como a coluna do banco. */
    static String chave(String area) {
        return Normalizer.normalize(area.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
