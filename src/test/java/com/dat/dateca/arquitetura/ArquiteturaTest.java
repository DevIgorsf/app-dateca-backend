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
    private static final Path ARESTAS = Path.of("src/test/resources/arquitetura/contextos.tsv");
    private static final String CABECALHO = "regra\torigem\tdestino\tsituacao\tmotivo";
    private static final String CABECALHO_ARESTAS = "origem\tdestino\tsituacao\tmotivo";
    private static final String PLATAFORMA = "plataforma";

    private static final Set<String> PACOTES = Set.of(
            "domain", "controller", "suporte", "operacao",
            "exam.api", "exam.application", "exam.domain",
            "importacao.api", "importacao.application", "importacao.domain");

    /**
     * Mapa da AR2 entre a origem atual e o contexto de destino (docs/arquitetura/modulos.md).
     * Cada entrada cobre o pacote ou a classe indicada e seus tipos aninhados. Os nomes de destino
     * reservam os pacotes que receberão o código migrado.
     */
    private static final Map<String, String> CONTEXTOS = Map.ofEntries(
            Map.entry("identidade", "identidade"),
            Map.entry("domain.user", "identidade"),
            Map.entry("infra.security", "identidade"),
            Map.entry("controller.AuthenticationController", "identidade"),
            Map.entry("academico", "academico"),
            Map.entry("domain.student", "academico"),
            Map.entry("domain.professor", "academico"),
            Map.entry("domain.course", "academico"),
            Map.entry("controller.StudentController", "academico"),
            Map.entry("controller.ProfessorController", "academico"),
            Map.entry("controller.CourseController", "academico"),
            Map.entry("questoes", "questoes"),
            Map.entry("domain.question", "questoes"),
            Map.entry("controller.QuestionController", "questoes"),
            Map.entry("controller.BancoEditorialController", "questoes"),
            Map.entry("controller.TaxonomiaController", "questoes"),
            Map.entry("importacao", "importacao"),
            Map.entry("avaliacoes", "avaliacoes"),
            Map.entry("exam", "avaliacoes"),
            Map.entry("domain.prova", "avaliacoes"),
            Map.entry("domain.simulado", "avaliacoes"),
            Map.entry("controller.ProvaController", "avaliacoes"),
            Map.entry("controller.SimuladoController", "avaliacoes"),
            Map.entry("aprendizado", "aprendizado"),
            Map.entry("domain.desempenho", "aprendizado"),
            Map.entry("domain.caderno", "aprendizado"),
            Map.entry("controller.DesempenhoController", "aprendizado"),
            Map.entry("controller.CadernoController", "aprendizado"),
            Map.entry("gamificacao", "gamificacao"),
            Map.entry("domain.gamificacao", "gamificacao"),
            Map.entry("domain.ranking", "gamificacao"),
            Map.entry("controller.GamificacaoController", "gamificacao"),
            Map.entry("controller.RankingController", "gamificacao"),
            Map.entry("social", "social"),
            Map.entry("domain.friendship", "social"),
            Map.entry("controller.FriendshipController", "social"),
            Map.entry("comunicacao", "comunicacao"),
            Map.entry("domain.email", "comunicacao"),
            Map.entry("avisos", "avisos"),
            Map.entry("domain.notificacao", "avisos"),
            Map.entry("controller.NotificacaoController", "avisos"),
            Map.entry("operacao", "operacao"),
            Map.entry("suporte", "suporte"),
            Map.entry("auditoria", "auditoria"),
            Map.entry("acesso", "acesso"),
            Map.entry("instituicoes", "instituicoes"),
            Map.entry("DatecaApplication", PLATAFORMA),
            Map.entry("controller.HomeController", PLATAFORMA),
            Map.entry("domain.Pagina", PLATAFORMA),
            Map.entry("infra.config", PLATAFORMA),
            Map.entry("infra.doc", PLATAFORMA),
            Map.entry("infra.exception", PLATAFORMA),
            Map.entry("infra.job", PLATAFORMA),
            Map.entry("shared", PLATAFORMA));

    private static JavaClasses importar() {
        return ArchConfiguration.withThreadLocalScope(config -> {
            config.setResolveMissingDependenciesFromClassPath(false);
            return new ClassFileImporter().importUrl(DatecaApplication.class.getProtectionDomain()
                    .getCodeSource().getLocation());
        });
    }

    static String contexto(String classe) {
        if (!classe.startsWith(RAIZ)) return null;
        String nome = classe.substring(RAIZ.length());
        String melhor = null;
        for (String chave : CONTEXTOS.keySet())
            if ((nome.equals(chave) || nome.startsWith(chave + ".") || nome.startsWith(chave + "$"))
                    && (melhor == null || chave.length() > melhor.length()))
                melhor = chave;
        return melhor == null ? null : CONTEXTOS.get(melhor);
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
        if (pacote(de, "contracts") && !destino.isPrimitive() && !para.startsWith("java.") && !pacote(para, "contracts"))
            regras.add("CONTRATOS");
        String origemContexto = contexto(de);
        String destinoContexto = contexto(para);
        if (destinoContexto != null && !destinoContexto.equals(origemContexto)
                && !PLATAFORMA.equals(destinoContexto) && !pacote(para, "contracts"))
            regras.add("CONTEXTO");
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
                var destino = dependencia.getTargetClass().getBaseComponentType();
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
                "Fronteiras de arquitetura. Consulte docs/arquitetura/testes.md\n"
                + "Dependências novas (" + novas.size() + "):\n" + String.join("\n", novas)
                + "\nExceções obsoletas a remover (" + registrados.size() + "):\n" + String.join("\n", registrados));
    }

    @Test
    void contextosSemArestasNovasECicloSomenteNoLegado() throws IOException {
        var classes = importar();
        var semContexto = new TreeSet<String>();
        var pares = new TreeMap<String, Set<String>>();
        for (var tipo : classes) {
            if (!tipo.getName().startsWith(RAIZ)) continue;
            String origem = contexto(tipo.getName());
            if (origem == null) {
                semContexto.add(tipo.getName());
                continue;
            }
            for (var dependencia : tipo.getDirectDependenciesFromSelf()) {
                var alvo = dependencia.getTargetClass().getBaseComponentType();
                String destino = contexto(alvo.getName());
                if (destino == null || destino.equals(origem) || PLATAFORMA.equals(destino)) continue;
                pares.computeIfAbsent(origem + "\t" + destino, k -> new TreeSet<>())
                        .add(tipo.getName() + " -> " + alvo.getName());
            }
        }
        assertTrue(semContexto.isEmpty(), () -> "Classes sem contexto no mapa da AR2: " + semContexto
                + ". Inclua o pacote em CONTEXTOS e em docs/arquitetura/modulos.md.");

        var relatorio = new ArrayList<String>();
        relatorio.add("origem\tdestino\treferencias\tclasses_origem\tciclo");
        var ciclos = ciclos(pares.keySet());
        for (var par : pares.entrySet()) {
            long origens = par.getValue().stream().map(r -> r.substring(0, r.indexOf(" -> "))).distinct().count();
            String[] lados = par.getKey().split("\t");
            boolean ciclo = ciclos.stream().anyMatch(c -> c.contains(lados[0]) && c.contains(lados[1]));
            relatorio.add(par.getKey() + "\t" + par.getValue().size() + "\t" + origens + "\t" + (ciclo ? "sim" : ""));
        }
        Files.write(Path.of("target/arquitetura-contextos.tsv"), relatorio);
        var detalhe = new ArrayList<String>();
        pares.forEach((par, refs) -> refs.forEach(r -> detalhe.add(par + "\t" + r)));
        Files.write(Path.of("target/arquitetura-contextos-detalhe.tsv"), detalhe);

        var registradas = lerArestas();
        var novas = new TreeSet<>(pares.keySet());
        novas.removeAll(registradas.keySet());
        var obsoletas = new TreeSet<>(registradas.keySet());
        obsoletas.removeAll(pares.keySet());
        assertTrue(novas.isEmpty() && obsoletas.isEmpty(), () ->
                "Dependências entre contextos. Consulte docs/arquitetura/modulos.md\n"
                + "Arestas novas (" + novas.size() + "):\n" + String.join("\n", novas)
                + "\nArestas obsoletas a remover (" + obsoletas.size() + "):\n" + String.join("\n", obsoletas));

        var alvo = new TreeSet<String>();
        registradas.forEach((aresta, situacao) -> { if (situacao.equals("ALVO")) alvo.add(aresta); });
        var ciclosAlvo = ciclos(alvo);
        assertTrue(ciclosAlvo.isEmpty(), () -> "Arestas ALVO formam ciclo: " + ciclosAlvo
                + ". Marque como RETIRAR a aresta que inverte a direção do mapa.");
    }

    /** Componentes fortemente conexos com mais de um contexto (Tarjan). */
    static List<Set<String>> ciclos(Collection<String> arestas) {
        var grafo = new TreeMap<String, Set<String>>();
        for (String aresta : arestas) {
            String[] lados = aresta.split("\t");
            grafo.computeIfAbsent(lados[0], k -> new TreeSet<>()).add(lados[1]);
            grafo.computeIfAbsent(lados[1], k -> new TreeSet<>());
        }
        var indice = new HashMap<String, Integer>();
        var menor = new HashMap<String, Integer>();
        var pilha = new ArrayDeque<String>();
        var resultado = new ArrayList<Set<String>>();
        for (String no : grafo.keySet())
            if (!indice.containsKey(no)) visitar(no, grafo, indice, menor, pilha, resultado);
        return resultado;
    }

    private static void visitar(String no, Map<String, Set<String>> grafo, Map<String, Integer> indice,
                                Map<String, Integer> menor, Deque<String> pilha, List<Set<String>> resultado) {
        indice.put(no, indice.size());
        menor.put(no, indice.get(no));
        pilha.push(no);
        for (String vizinho : grafo.get(no)) {
            if (!indice.containsKey(vizinho)) {
                visitar(vizinho, grafo, indice, menor, pilha, resultado);
                menor.put(no, Math.min(menor.get(no), menor.get(vizinho)));
            } else if (pilha.contains(vizinho)) {
                menor.put(no, Math.min(menor.get(no), indice.get(vizinho)));
            }
        }
        if (menor.get(no).equals(indice.get(no))) {
            var componente = new TreeSet<String>();
            String atual;
            do {
                atual = pilha.pop();
                componente.add(atual);
            } while (!atual.equals(no));
            if (componente.size() > 1) resultado.add(componente);
        }
    }

    @Test
    void detectaCicloEntreContextos() {
        var arestas = List.of("a\tb", "b\tc", "c\ta", "c\td");
        assertEquals(List.of(Set.of("a", "b", "c")), ciclos(arestas));
        assertTrue(ciclos(List.of("a\tb", "b\tc")).isEmpty());
        assertEquals("identidade", contexto("com.dat.dateca.controller.AuthenticationController$Resposta"));
        assertEquals("avaliacoes", contexto("com.dat.dateca.exam.domain.Exam"));
        assertEquals(PLATAFORMA, contexto("com.dat.dateca.DatecaApplication"));
        assertEquals(PLATAFORMA, contexto("com.dat.dateca.domain.Pagina"));
        assertEquals("suporte", contexto("com.dat.dateca.suporte.ContasController"));
        assertNull(contexto("com.dat.dateca.domain.Nova"));
        assertNull(contexto("com.dat.dateca.controller.NovoController"));
    }

    private static Set<String> lerInventario() throws IOException {
        var linhas = Files.readAllLines(INVENTARIO);
        assertEquals(CABECALHO, linhas.getFirst());
        var chaves = new TreeSet<String>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] campos = linha.split("\t", -1);
            assertEquals(5, campos.length, linha);
            assertTrue(campos[3].matches("ACEITA|RETIRAR") && !campos[4].isBlank(),
                    "Informe situação ACEITA ou RETIRAR e motivo em " + linha);
            assertTrue(chaves.add(String.join("\t", campos[0], campos[1], campos[2])), "Exceção repetida " + linha);
        }
        return chaves;
    }

    private static Map<String, String> lerArestas() throws IOException {
        var linhas = Files.readAllLines(ARESTAS);
        assertEquals(CABECALHO_ARESTAS, linhas.getFirst());
        var arestas = new TreeMap<String, String>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] campos = linha.split("\t", -1);
            assertEquals(4, campos.length, linha);
            assertTrue(campos[2].matches("ALVO|RETIRAR") && !campos[3].isBlank(),
                    "Informe situação ALVO ou RETIRAR e motivo em " + linha);
            assertNull(arestas.put(campos[0] + "\t" + campos[1], campos[2]), "Aresta repetida " + linha);
        }
        return arestas;
    }
}
