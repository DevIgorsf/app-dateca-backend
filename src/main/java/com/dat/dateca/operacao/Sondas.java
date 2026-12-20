package com.dat.dateca.operacao;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.core.env.Environment;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static com.dat.dateca.operacao.Operacao.App;

@Component
public class Sondas {
    /** Resposta do login usada só pela sonda. Não registrar os tokens. */
    record Sessao(String token, String refreshToken) {
        @Override public String toString() { return "Sessao[redigida]"; }
    }

    private final Operacao operacao;
    private final Environment env;
    private final MeterRegistry metricas;
    private final AtomicBoolean rodando=new AtomicBoolean();
    private final Map<App,AtomicInteger> falhas=new java.util.concurrent.ConcurrentHashMap<>();

    public Sondas(Operacao operacao, Environment env, MeterRegistry metricas) {
        this.operacao=operacao;
        this.env=env;
        this.metricas=metricas;
    }

    @Scheduled(initialDelayString="PT15S",fixedDelayString="PT5M")
    public void verificar() {
        Integer porta=env.getProperty("local.server.port",Integer.class);
        if (porta==null || !rodando.compareAndSet(false,true)) return;
        Thread.startVirtualThread(()-> {
            try {
                var http=new SimpleClientHttpRequestFactory();
                http.setConnectTimeout(3000);
                http.setReadTimeout(8000);
                var api=RestClient.builder().requestFactory(http).baseUrl("http://127.0.0.1:"+porta).build();
                medir(App.API, "Infraestrutura", "Verificar disponibilidade, banco e conexões no Grafana.",
                        ()->api.get().uri("/actuator/health").retrieve().toBodilessEntity());
                conta(api,App.PROFESSOR,"/turmas","Verificar login do professor e acesso às turmas.");
                conta(api,App.ALUNO,"/turmas/minhas","Verificar login e vínculo do aluno com o perfil.");
            } finally { rodando.set(false); }
        });
    }

    private void conta(RestClient api,App app,String url,String procedimento) {
        String prefixo="DATECA_SONDA_"+app+"_";
        String login=env.getProperty(prefixo+"LOGIN","");
        String senha=env.getProperty(prefixo+"SENHA","");
        if (login.isBlank() || senha.isBlank()) return;
        medir(app,"Suporte acadêmico",procedimento,()->{
            var sessao=api.post().uri("/login").body(Map.of("login",login,"password",senha))
                    .retrieve().body(Sessao.class);
            if (sessao==null || sessao.token()==null) throw new IllegalStateException();
            try {
                api.get().uri(url).headers(h->h.setBearerAuth(sessao.token())).retrieve().toBodilessEntity();
            } finally {
                api.post().uri("/login/logout").body(Map.of("refreshToken",sessao.refreshToken())).retrieve().toBodilessEntity();
            }
        });
    }

    void medir(App app,String responsavel,String procedimento,Runnable executar) {
        var contador=falhas.computeIfAbsent(app,a->metricas.gauge("dateca.sonda.falhas",
                java.util.List.of(io.micrometer.core.instrument.Tag.of("aplicacao",a.name())),new AtomicInteger()));
        try {
            executar.run();
            contador.set(0);
        } catch (RuntimeException e) {
            if (contador.incrementAndGet()==2)
                org.slf4j.LoggerFactory.getLogger(Sondas.class).warn("Falhas consecutivas na sonda {}. {}. {}",app,responsavel,procedimento);
        }
        operacao.sonda(app,contador.get(),responsavel,procedimento);
    }
}
