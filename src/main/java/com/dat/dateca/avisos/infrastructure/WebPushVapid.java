package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.application.EntregaPush;
import com.dat.dateca.avisos.domain.InscricaoPush;
import com.dat.dateca.avisos.domain.MensagemPush;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Web Push com VAPID (RFC 8292) e conteúdo cifrado (RFC 8291), direto no serviço de push do navegador, sem SDK nem
 * serviço pago. As chaves vêm de {@code DATECA_VAPID_PUBLIC} e {@code DATECA_VAPID_PRIVATE} (base64url, P-256); sem
 * elas, ou com um par que não confere, o push fica desligado e os avisos continuam só na central.
 */
@Component
class WebPushVapid implements EntregaPush {
    private static final Logger log = LoggerFactory.getLogger(WebPushVapid.class);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Duration VALIDADE = Duration.ofHours(12);
    /** Quanto o serviço de push guarda a mensagem com o aparelho desligado. */
    private static final int TTL = 600;

    private final String publica;
    private final ECPrivateKey privada;
    private final String assunto;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final Map<String, Assinatura> assinaturas = new ConcurrentHashMap<>();

    private record Assinatura(String jwt, Instant renovarEm) {}

    WebPushVapid(@Value("${DATECA_VAPID_PUBLIC:}") String publica, @Value("${DATECA_VAPID_PRIVATE:}") String privada,
                 @Value("${DATECA_VAPID_SUBJECT:${DATECA_CLIENT_URL:http://localhost:4200}}") String assunto, Clock clock) {
        this.clock = clock;
        this.assunto = assunto;
        ECPrivateKey chave = null;
        if (!publica.isBlank() && !privada.isBlank()) {
            try {
                chave = CifraWebPush.privada(Base64.getUrlDecoder().decode(privada.strip()));
                conferir(Base64.getUrlDecoder().decode(publica.strip()), chave);
            } catch (GeneralSecurityException | IllegalArgumentException e) {
                log.warn("Chaves VAPID inválidas: o push no celular fica desligado ({})", e.getMessage());
                chave = null;
            }
        }
        this.privada = chave;
        this.publica = chave == null ? null : publica.strip();
    }

    @Override
    public Optional<String> chavePublica() {
        return Optional.ofNullable(publica);
    }

    @Override
    public Resultado entregar(InscricaoPush inscricao, MensagemPush mensagem) {
        if (privada == null) return Resultado.FALHOU;
        try {
            URI destino = URI.create(inscricao.endpoint());
            byte[] corpo = CifraWebPush.cifrar(conteudo(mensagem), inscricao.chavePublica(), inscricao.segredo());
            var pedido = HttpRequest.newBuilder(destino).timeout(Duration.ofSeconds(10))
                    .header("TTL", String.valueOf(TTL))
                    .header("Urgency", "high")
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("Authorization", "vapid t=" + jwt(destino) + ", k=" + publica)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(corpo)).build();
            int status = http.send(pedido, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 200 && status < 300) return Resultado.ENTREGUE;
            if (status == 404 || status == 410) return Resultado.EXPIRADA;
            log.info("Serviço de push {} recusou a mensagem com status {}", destino.getHost(), status);
            return Resultado.FALHOU;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resultado.FALHOU;
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            log.info("Falha ao enviar push: {}", e.getMessage());
            return Resultado.FALHOU;
        }
    }

    /** O JWT vale 12 horas por serviço de push; é renovado na metade da validade. */
    String jwt(URI destino) throws GeneralSecurityException {
        String audiencia = destino.getScheme() + "://" + destino.getAuthority();
        Instant agora = clock.instant();
        var atual = assinaturas.get(audiencia);
        if (atual != null && agora.isBefore(atual.renovarEm())) return atual.jwt();
        String cabecalho = B64.encodeToString("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));
        String corpo = B64.encodeToString(("{\"aud\":\"" + json(audiencia) + "\",\"exp\":"
                + agora.plus(VALIDADE).getEpochSecond() + ",\"sub\":\"" + json(assunto) + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        String assinado = cabecalho + "." + corpo;
        String jwt = assinado + "." + B64.encodeToString(assinar(assinado.getBytes(StandardCharsets.US_ASCII), privada));
        assinaturas.put(audiencia, new Assinatura(jwt, agora.plus(VALIDADE.dividedBy(2))));
        return jwt;
    }

    static byte[] conteudo(MensagemPush m) {
        String json = "{\"titulo\":\"" + json(m.titulo()) + "\",\"mensagem\":\"" + json(m.mensagem())
                + "\",\"link\":" + (m.link() == null ? "null" : "\"" + json(m.link()) + "\"")
                + ",\"categoria\":\"" + m.categoria().name() + "\",\"tag\":\"" + json(m.tag()) + "\"}";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    static String json(String texto) {
        var saida = new StringBuilder(texto.length() + 8);
        for (char c : texto.toCharArray()) {
            switch (c) {
                case '"' -> saida.append("\\\"");
                case '\\' -> saida.append("\\\\");
                case '\n' -> saida.append("\\n");
                case '\r' -> saida.append("\\r");
                case '\t' -> saida.append("\\t");
                default -> {
                    if (c < 0x20) saida.append(String.format("\\u%04x", (int) c));
                    else saida.append(c);
                }
            }
        }
        return saida.toString();
    }

    /** ES256 no formato do JWT: r e s com 32 bytes cada, sem DER. */
    private static byte[] assinar(byte[] dados, ECPrivateKey chave) throws GeneralSecurityException {
        var assinatura = Signature.getInstance("SHA256withECDSAinP1363Format");
        assinatura.initSign(chave);
        assinatura.update(dados);
        return assinatura.sign();
    }

    /** Confere que a chave pública é a da privada, assinando e verificando um texto. */
    private static void conferir(byte[] publica, ECPrivateKey privada) throws GeneralSecurityException {
        byte[] teste = "dateca".getBytes(StandardCharsets.US_ASCII);
        var verificacao = Signature.getInstance("SHA256withECDSAinP1363Format");
        verificacao.initVerify(CifraWebPush.publica(publica));
        verificacao.update(teste);
        if (!verificacao.verify(assinar(teste, privada)))
            throw new GeneralSecurityException("a chave pública não é a da privada");
    }
}
