package com.dat.dateca.arquitetura;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SQL e JPQL não aparecem no bytecode que o ArquiteturaTest analisa. Este teste lê os textos de consulta no código e
 * compara as tabelas citadas com o módulo dono (docs/arquitetura/testes.md). Consultas montadas com o nome da tabela
 * em variável não são reconhecidas.
 */
class TabelasTest {
    private static final Path CODIGO = Path.of("src/main/java");
    private static final Path MIGRACOES = Path.of("src/main/resources/db/migration");
    private static final Path TABELAS = Path.of("src/test/resources/arquitetura/tabelas.tsv");
    private static final Path ACESSOS = Path.of("src/test/resources/arquitetura/tabelas-entre-modulos.tsv");

    private static final Pattern TEXTO = Pattern.compile("\"\"\"(.*?)\"\"\"|\"((?:[^\"\\\\\\n]|\\\\.)*)\"", Pattern.DOTALL);
    private static final Pattern ENTIDADE = Pattern.compile("(?m)^@(?:jakarta\\.persistence\\.)?Entity(?:\\(\\s*(?:name\\s*=\\s*)?\"(\\w+)\"\\s*\\))?");
    private static final Pattern ESCRITA = Pattern.compile(
            "\\b(?:insert\\s+(?:ignore\\s+)?into|delete\\s+from|replace\\s+into|update)\\s+`?(\\w+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEITURA = Pattern.compile(
            "\\b(?:from|join)\\s+`?(\\w+)`?((?:(?:\\s+as)?\\s+\\w+)?(?:\\s*,\\s*\\w+(?:\\s+as)?\\s+\\w+)*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SEGUINTE = Pattern.compile(",\\s*(\\w+)");

    record Acesso(String classe, String tabela, String tipo) {
        @Override public String toString() { return classe + "\t" + tabela + "\t" + tipo; }
    }

    /** Relações citadas em um texto de consulta. {@code conhecidas} traduz tabela, view ou entidade para o nome registrado. */
    static Set<Acesso> acessos(String classe, String consulta, Map<String, String> conhecidas) {
        var achados = new LinkedHashSet<Acesso>();
        for (Matcher m = ESCRITA.matcher(consulta); m.find(); ) incluir(achados, classe, m.group(1), "ESCRITA", conhecidas);
        for (Matcher m = LEITURA.matcher(consulta); m.find(); ) {
            boolean exclusao = consulta.substring(0, m.start()).stripTrailing().toLowerCase(Locale.ROOT).endsWith("delete");
            if (!exclusao) incluir(achados, classe, m.group(1), "LEITURA", conhecidas);
            for (Matcher s = SEGUINTE.matcher(m.group(2)); s.find(); )
                incluir(achados, classe, s.group(1), "LEITURA", conhecidas);
        }
        return achados;
    }

    private static void incluir(Set<Acesso> achados, String classe, String nome, String tipo, Map<String, String> conhecidas) {
        String tabela = conhecidas.getOrDefault(nome, conhecidas.get(nome.toLowerCase(Locale.ROOT)));
        if (tabela != null) achados.add(new Acesso(classe, tabela, tipo));
    }

    private static List<String> consultas(String codigo) {
        // Une literais concatenados, para reconhecer uma cláusula dividida entre linhas.
        String unido = codigo.replaceAll("(?<!\")\"\\s*\\+\\s*\"(?!\")", "");
        var textos = new ArrayList<String>();
        for (Matcher m = TEXTO.matcher(unido); m.find(); ) textos.add(m.group(1) != null ? m.group(1) : m.group(2));
        return textos;
    }

    private static Map<String, String> donos() throws IOException {
        var linhas = Files.readAllLines(TABELAS);
        assertEquals("tabela\tmodulo", linhas.getFirst());
        var donos = new TreeMap<String, String>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] campos = linha.split("\t", -1);
            assertEquals(2, campos.length, linha);
            assertNull(donos.put(campos[0], campos[1]), "Tabela repetida " + linha);
        }
        return donos;
    }

    private static Set<String> criadas() throws IOException {
        var criadas = new TreeSet<String>();
        List<Path> arquivos;
        try (var caminhos = Files.list(MIGRACOES)) {
            arquivos = caminhos.sorted(Comparator.comparingInt(TabelasTest::versao)).toList();
        }
        var comando = Pattern.compile("(?i)\\b(create|drop)\\s+(?:or\\s+replace\\s+)?(?:table|view)\\s+(?:if\\s+(?:not\\s+)?exists\\s+)?`?(\\w+)");
        for (Path arquivo : arquivos)
            for (Matcher m = comando.matcher(Files.readString(arquivo)); m.find(); ) {
                String nome = m.group(2).toLowerCase(Locale.ROOT);
                if (m.group(1).equalsIgnoreCase("create")) criadas.add(nome);
                else criadas.remove(nome);
            }
        return criadas;
    }

    private static int versao(Path arquivo) {
        Matcher m = Pattern.compile("V(\\d+)__").matcher(arquivo.getFileName().toString());
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    @Test
    void consultasRespeitamODonoDaTabela() throws IOException {
        var donos = donos();
        assertEquals(criadas(), new TreeSet<>(donos.keySet()), "Registre o módulo dono em tabelas.tsv.");

        var codigos = new TreeMap<String, String>();
        try (var caminhos = Files.walk(CODIGO)) {
            for (Path p : caminhos.filter(c -> c.toString().endsWith(".java")).toList()) {
                String nome = CODIGO.relativize(p).toString().replace(java.io.File.separatorChar, '.');
                codigos.put(nome.substring(0, nome.length() - 5), Files.readString(p));
            }
        }
        var conhecidas = new HashMap<String, String>();
        donos.keySet().forEach(t -> conhecidas.put(t, t));
        for (var codigo : codigos.entrySet()) {
            Matcher m = ENTIDADE.matcher(codigo.getValue());
            if (!m.find()) continue;
            String classe = codigo.getKey().substring(codigo.getKey().lastIndexOf('.') + 1);
            Matcher t = Pattern.compile("@(?:jakarta\\.persistence\\.)?Table\\s*\\(\\s*(?:name\\s*=\\s*)?\"(\\w+)\"").matcher(codigo.getValue());
            Matcher v = Pattern.compile("@(?:org\\.hibernate\\.annotations\\.)?Subselect\\(\\s*\"[^\"]*?\\bfrom\\s+(\\w+)").matcher(codigo.getValue());
            String tabela = t.find() ? t.group(1) : v.find() ? v.group(1)
                    : classe.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
            assertTrue(donos.containsKey(tabela), () -> "Entidade " + classe + " sem tabela conhecida: " + tabela);
            assertEquals(donos.get(tabela), ArquiteturaTest.contexto(codigo.getKey()), "Dono de " + tabela);
            conhecidas.put(m.group(1) != null ? m.group(1) : classe, tabela);
        }

        var encontrados = new TreeSet<String>();
        for (var codigo : codigos.entrySet()) {
            String modulo = ArquiteturaTest.contexto(codigo.getKey());
            for (String consulta : consultas(codigo.getValue()))
                for (Acesso a : acessos(codigo.getKey(), consulta, conhecidas))
                    if (!donos.get(a.tabela()).equals(modulo)) encontrados.add(a.toString());
        }
        Files.createDirectories(Path.of("target"));
        Files.write(Path.of("target/arquitetura-tabelas.tsv"), encontrados);

        var linhas = Files.readAllLines(ACESSOS);
        assertEquals("classe\ttabela\ttipo\tmotivo", linhas.getFirst());
        var registrados = new TreeSet<String>();
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] campos = linha.split("\t", -1);
            assertTrue(campos.length == 4 && !campos[3].isBlank(), "Informe o motivo em " + linha);
            assertEquals("LEITURA", campos[2], "Só o módulo dono escreve na tabela: " + linha);
            assertTrue(registrados.add(String.join("\t", campos[0], campos[1], campos[2])), "Acesso repetido " + linha);
        }
        var novos = new TreeSet<>(encontrados);
        novos.removeAll(registrados);
        registrados.removeAll(encontrados);
        assertTrue(novos.isEmpty() && registrados.isEmpty(), () ->
                "Consultas a tabelas de outro módulo. Consulte docs/arquitetura/testes.md\n"
                + "Acessos novos (" + novos.size() + "):\n" + String.join("\n", novos)
                + "\nRegistros obsoletos a remover (" + registrados.size() + "):\n" + String.join("\n", registrados));
    }

    @Test
    void reconheceAsFormasDeConsulta() {
        var conhecidas = Map.of("prova", "prova", "turma", "turma", "Student", "student", "Usuario", "usuarios");
        assertEquals(Set.of(new Acesso("X", "student", "LEITURA"), new Acesso("X", "usuarios", "LEITURA")),
                acessos("X", "select p from Student p, Usuario u where p.id=u.id", conhecidas));
        assertEquals(Set.of(new Acesso("X", "turma", "ESCRITA"), new Acesso("X", "prova", "LEITURA")),
                acessos("X", "UPDATE turma SET nome=(select titulo\n from prova limit 1)", conhecidas));
        assertEquals(Set.of(new Acesso("X", "prova", "ESCRITA")), acessos("X", "delete from prova where id=?", conhecidas));
        assertEquals(List.of("select 1 from prova"), consultas("db.query(\"select 1 from \"\n + \"prova\")"));
        assertTrue(acessos("X", "Prova removida da turma", conhecidas).isEmpty());
    }
}
