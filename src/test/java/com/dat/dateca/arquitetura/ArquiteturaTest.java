package com.dat.dateca.arquitetura;

import com.dat.dateca.DatecaApplication;
import com.tngtech.archunit.ArchConfiguration;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ArquiteturaTest {
    private static final String RAIZ = "com.dat.dateca.";
    private static final Path INVENTARIO = Path.of("src/test/resources/arquitetura/legado.tsv");
    private static final String CABECALHO = "regra\torigem\tdestino\tfase\tmotivo";

    private static final Set<String> PACOTES = Set.of(
            "domain", "controller", "suporte", "operacao",
            "exam.api", "exam.application", "exam.domain",
            "importacao.api", "importacao.application", "importacao.domain");

    private static JavaClasses importar() {
        return ArchConfiguration.withThreadLocalScope(config -> {
            config.setResolveMissingDependenciesFromClassPath(false);
            return new ClassFileImporter().importUrl(DatecaApplication.class.getProtectionDomain()
                    .getCodeSource().getLocation());
        });
    }

    private static boolean pacote(String tipo, String parte) {
        return tipo.startsWith(RAIZ) && tipo.contains("." + parte + ".");
    }

    private static boolean api(JavaClass tipo) {
        return pacote(tipo.getName(), "api") || pacote(tipo.getName(), "controller")
                || tipo.getSimpleName().endsWith("Controller")
                || tipo.isAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                || tipo.isAnnotatedWith("org.springframework.stereotype.Controller");
    }

    private static boolean banco(String nome) {
        return nome.startsWith("java.sql.") || nome.startsWith("javax.sql.")
                || nome.startsWith("org.springframework.jdbc.") || nome.startsWith("jakarta.persistence.")
                || nome.startsWith("javax.persistence.") || nome.startsWith("org.hibernate.")
                || nome.startsWith("org.springframework.orm.") || nome.startsWith("org.springframework.data.");
    }

    private static boolean repositorioConcreto(JavaClass classe) {
        return classe.getName().startsWith(RAIZ) && classe.getAllRawInterfaces().stream()
                .anyMatch(i -> i.getName().startsWith("org.springframework.data."));
    }

    private static Set<String> regras(JavaClass origem, JavaClass destino) {
        String de = origem.getName();
        String para = destino.getName();
        Set<String> regras = new TreeSet<>();
        boolean infra = pacote(para, "infrastructure") || pacote(para, "infra");
        if (pacote(de, "domain")) {
            if (banco(para)) regras.add("DOM_BANCO");
            else if (para.startsWith("org.springframework.")) regras.add("DOM_SPRING");
            if (infra || pacote(para, "api") || pacote(para, "application") || pacote(para, "controller"))
                regras.add("DOM_CAMADA");
        }
        if (pacote(de, "application") && (infra || banco(para) || repositorioConcreto(destino)))
            regras.add("APP_PERSISTENCIA");
        if (api(origem) && (banco(para) || pacote(para, "persistence") || repositorioConcreto(destino)))
            regras.add("API_BANCO");
        // AR2 definirá as demais fronteiras. Os dois módulos já separados têm referências nos dois sentidos.
        if ((de.startsWith(RAIZ + "exam.") && para.startsWith(RAIZ + "importacao.")
                || de.startsWith(RAIZ + "importacao.") && para.startsWith(RAIZ + "exam."))
                && !pacote(para, "contracts"))
            regras.add("EXAM_IMPORTACAO");
        return regras;
    }

    @Test
    void respeitaFronteirasSemAmpliarOLegado() throws IOException {
        var classes = importar();
        var encontrados = new TreeSet<String>();
        var ausentes = new TreeSet<>(PACOTES);
        for (var tipo : classes) {
            if (!tipo.getName().startsWith(RAIZ)) continue;
            ausentes.removeIf(pacote -> tipo.getName().startsWith(RAIZ + pacote + "."));
            for (var dependencia : tipo.getDirectDependenciesFromSelf()) {
                var destino = dependencia.getTargetClass();
                for (String regra : regras(tipo, destino))
                    encontrados.add(regra + "\t" + tipo.getName() + "\t" + destino.getName());
            }
        }
        assertTrue(ausentes.isEmpty(), () -> "Pacotes ausentes na análise: " + ausentes
                + ". Verifique a importação ou atualize o mapa de módulos.");
        Files.write(Path.of("target/arquitetura-atual.tsv"), encontrados);
        var registrados = lerInventario();
        var novas = new TreeSet<>(encontrados);
        novas.removeAll(registrados);
        registrados.removeAll(encontrados);
        assertTrue(novas.isEmpty() && registrados.isEmpty(), () ->
                "Fronteiras da AR1. Consulte docs/arquitetura/testes.md\n"
                + "Dependências novas (" + novas.size() + "):\n" + String.join("\n", novas)
                + "\nExceções obsoletas a remover (" + registrados.size() + "):\n" + String.join("\n", registrados));
    }

    private static Set<String> lerInventario() throws IOException {
        var linhas = Files.readAllLines(INVENTARIO);
        assertEquals(CABECALHO, linhas.getFirst());
        var chaves = new TreeSet<String>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] campos = linha.split("\t", -1);
            assertEquals(5, campos.length, linha);
            assertTrue(campos[3].matches("AR([2-9]|10)") && !campos[4].isBlank(), "Informe fase e motivo em " + linha);
            assertTrue(chaves.add(String.join("\t", campos[0], campos[1], campos[2])), "Exceção repetida " + linha);
        }
        return chaves;
    }
}
