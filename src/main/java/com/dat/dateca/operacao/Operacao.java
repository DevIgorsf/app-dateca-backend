package com.dat.dateca.operacao;

import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class Operacao implements com.dat.dateca.operacao.contracts.RegistroOperacao {
    public enum App { PROFESSOR, ALUNO, API, COBRANCA }
    public enum Etapa { CARREGAMENTO, JAVASCRIPT, NAVEGACAO, LOGIN, RASCUNHO, ARQUIVO, PUBLICACAO,
        RELATORIO, INICIO, SALVAMENTO, RETOMADA, ENVIO, RESULTADO, REQUISICAO }
    public enum Estado { INICIO, SUCESSO, FALHA, REJEICAO, ABANDONO }
    public record Sinal(@NotNull App app, @NotNull Etapa etapa, @NotNull Estado estado,
                        @NotNull UUID operacao, @NotNull UUID requisicao,
                        @NotNull @Min(0) @Max(3600000) Integer ms,
                        @NotNull @Pattern(regexp="[0-9]+[.][0-9]+[.][0-9]+") @Size(max=20) String versao) {}
    record Amostra(Instant data, String nome, Estado estado, UUID operacao, UUID requisicao, int ms, String versao) {}
    public record Linha(App app, String nome, long inicios, long sucessos, long falhas, long rejeicoes,
                        long abandonos, Integer p95, Instant ultima) {}
    public record Resumo(App app, String versao, Instant ultima, boolean parcial, List<Linha> linhas) {}
    public record Ocorrencia(App app, String nome, Estado estado, UUID operacao, UUID requisicao, Instant data) {}
    public record Sonda(App app, Instant data, int falhasSeguidas, String responsavel, String procedimento) {}
    public record Painel(String ambiente, Instant coleta, Instant desde, int minutos, List<Resumo> aplicacoes,
                         List<Ocorrencia> recentes, Integer fila, Instant ultimaTarefa, List<Sonda> sondas, String grafana) {}

    private static final int LIMITE = 20000;
    private final Map<App, ArrayDeque<Amostra>> amostras = new EnumMap<>(App.class);
    private final Map<App, Instant> descartada = new ConcurrentHashMap<>();
    private final Map<App, Sonda> sondas = new ConcurrentHashMap<>();
    private final Clock clock;
    private final JdbcTemplate db;
    private final String ambiente;
    private final Instant desde;
    private volatile Instant ultimaTarefa;
    @Value("${dateca.grafana.url:}") private String grafana;
    @Value("${dateca.versao:0.0.2}") private String versao;

    public Operacao(Clock clock, JdbcTemplate db, Environment env) {
        this.clock=clock;
        this.db=db;
        desde=clock.instant();
        ambiente=String.join(", ",env.getActiveProfiles().length==0?env.getDefaultProfiles():env.getActiveProfiles());
        for (var app:App.values()) amostras.put(app,new ArrayDeque<>());
    }

    @Override public void tarefaConcluida() { ultimaTarefa=clock.instant(); }

    public void sonda(App app, int falhas, String responsavel, String procedimento) {
        sondas.put(app,new Sonda(app,clock.instant(),falhas,responsavel,procedimento));
    }

    public void receber(Sinal sinal) {
        if (sinal.app()!=App.PROFESSOR && sinal.app()!=App.ALUNO) throw new IllegalArgumentException();
        adicionar(sinal.app(),new Amostra(clock.instant(),sinal.etapa().name(),sinal.estado(),sinal.operacao(),
                sinal.requisicao(),sinal.ms(),sinal.versao()));
    }

    @Override public void api(String rota, int status, UUID operacao, UUID requisicao, long ms) {
        var estado=status>=500?Estado.FALHA:status>=400?Estado.REJEICAO:Estado.SUCESSO;
        adicionar(App.API,new Amostra(clock.instant(),rota,estado,operacao,requisicao,(int)Math.min(ms,3600000),versao));
    }

    private void adicionar(App app, Amostra item) {
        var fila=amostras.get(app);
        synchronized (fila) {
            if (fila.size()>=LIMITE) descartada.put(app,fila.removeFirst().data());
            fila.addLast(item);
        }
    }

    public Painel painel(int minutos, App filtro) {
        Instant agora=clock.instant(), corte=agora.minusSeconds(minutos*60L);
        List<Resumo> resumos=new ArrayList<>();
        List<Ocorrencia> erros=new ArrayList<>();
        for (var app:App.values()) {
            if (filtro!=null && filtro!=app) continue;
            var fila=amostras.get(app);
            List<Amostra> copia;
            synchronized (fila) { copia=List.copyOf(fila); }
            var dados=copia.stream().filter(a->!a.data().isBefore(corte)).toList();
            var grupos=dados.stream().collect(Collectors.groupingBy(Amostra::nome,TreeMap::new,Collectors.toList()));
            var linhas=grupos.entrySet().stream().map(e->linha(app,e.getKey(),e.getValue())).toList();
            var ultima=dados.isEmpty()?null:dados.getLast();
            resumos.add(new Resumo(app,ultima==null?null:ultima.versao(),ultima==null?null:ultima.data(),
                    descartada.getOrDefault(app,Instant.MIN).isAfter(corte),linhas));
            dados.stream().filter(a->a.estado()!=Estado.INICIO && a.estado()!=Estado.SUCESSO)
                    .forEach(a->erros.add(new Ocorrencia(app,a.nome(),a.estado(),a.operacao(),a.requisicao(),a.data())));
        }
        Integer fila=null;
        if (filtro==null || filtro==App.API) {
            try {
                fila=db.queryForObject("""
                        select count(*) from import_jobs where deleted_at is null
                        and status in ('PENDENTE','EXTRAINDO_TEXTO','EXTRAINDO_IA')
                        """,Integer.class);
            } catch (org.springframework.dao.DataAccessException ignored) {
                // A indisponibilidade da fila não deve ocultar os demais indicadores.
            }
        }
        return new Painel(ambiente,agora,desde,minutos,resumos,
                erros.stream().sorted(Comparator.comparing(Ocorrencia::data).reversed()).limit(30).toList(),
                fila,ultimaTarefa,sondas.values().stream().filter(s->filtro==null||s.app()==filtro)
                .sorted(Comparator.comparing(Sonda::app)).toList(),grafana);
    }

    private Linha linha(App app, String nome, List<Amostra> dados) {
        var contagem=new EnumMap<Estado,Long>(Estado.class);
        var duracoes=new ArrayList<Integer>();
        for (var a:dados) {
            contagem.merge(a.estado(),1L,Long::sum);
            if (a.estado()!=Estado.INICIO && a.estado()!=Estado.ABANDONO) duracoes.add(a.ms());
        }
        duracoes.sort(Integer::compare);
        return new Linha(app,nome,contagem.getOrDefault(Estado.INICIO,0L),contagem.getOrDefault(Estado.SUCESSO,0L),
                contagem.getOrDefault(Estado.FALHA,0L),contagem.getOrDefault(Estado.REJEICAO,0L),
                contagem.getOrDefault(Estado.ABANDONO,0L),
                duracoes.isEmpty()?null:duracoes.get((int)Math.ceil(duracoes.size()*.95)-1),dados.getLast().data());
    }
}
