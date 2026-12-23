package com.dat.dateca.avisos.infrastructure;

import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.MensagemPush;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WebPushVapidTest {
    private static final Base64.Decoder D = Base64.getUrlDecoder();
    private static final Base64.Encoder E = Base64.getUrlEncoder().withoutPadding();

    /** Exemplo do apêndice A da RFC 8291, com a chave efêmera e o sal fixos. */
    @Test
    void cifraIgualAoExemploDaRfc8291() throws Exception {
        var efemera = new KeyPair(
                CifraWebPush.publica(D.decode("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")),
                CifraWebPush.privada(D.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")));
        byte[] corpo = CifraWebPush.cifrar("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                D.decode("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
                D.decode("BTBZMqHH6r4Tts7J_aSIgg"), efemera, D.decode("DGv6ra1nlYgDCS1FRnbzlw"));
        assertThat(E.encodeToString(corpo)).isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlml"
                + "MoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    /** O navegador decifra com a própria chave privada e o segredo, como na RFC 8291. */
    @Test
    void navegadorDecifraOConteudo() throws Exception {
        KeyPair navegador = par();
        byte[] segredo = new byte[16];
        new java.security.SecureRandom().nextBytes(segredo);
        byte[] publicaDoNavegador = CifraWebPush.bruta((ECPublicKey) navegador.getPublic());
        var mensagem = new MensagemPush(1, UUID.randomUUID(), Categoria.DUELO_CONVITE, "Duelo \"já\"",
                "Ana chamou você\npara um duelo.", "/client/duelo", "duelo:1");

        byte[] corpo = CifraWebPush.cifrar(WebPushVapid.conteudo(mensagem), publicaDoNavegador, segredo);

        var leitura = ByteBuffer.wrap(corpo);
        byte[] sal = new byte[16];
        leitura.get(sal);
        assertThat(leitura.getInt()).isEqualTo(4096);
        byte[] publicaDoServidor = new byte[leitura.get()];
        leitura.get(publicaDoServidor);
        byte[] cifrado = new byte[leitura.remaining()];
        leitura.get(cifrado);

        var acordo = KeyAgreement.getInstance("ECDH");
        acordo.init(navegador.getPrivate());
        acordo.doPhase(CifraWebPush.publica(publicaDoServidor), true);
        byte[] ikm = CifraWebPush.expandir(CifraWebPush.hmac(segredo, acordo.generateSecret()), CifraWebPush.juntar(
                "WebPush: info\0".getBytes(StandardCharsets.US_ASCII), publicaDoNavegador, publicaDoServidor), 32);
        byte[] prk = CifraWebPush.hmac(sal, ikm);
        var aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(CifraWebPush.expandir(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16), "AES"),
                new GCMParameterSpec(128, CifraWebPush.expandir(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12)));
        byte[] claro = aes.doFinal(cifrado);

        assertThat(claro[claro.length - 1]).as("delimitador do último registro").isEqualTo((byte) 2);
        assertThat(new String(Arrays.copyOf(claro, claro.length - 1), StandardCharsets.UTF_8)).isEqualTo(
                "{\"titulo\":\"Duelo \\\"já\\\"\",\"mensagem\":\"Ana chamou você\\npara um duelo.\",\"link\":\"/client/duelo\","
                        + "\"categoria\":\"DUELO_CONVITE\",\"tag\":\"duelo:1\"}");
    }

    @Test
    void jwtAssinadoComAChaveVapidParaOServicoDePush() throws Exception {
        KeyPair vapid = par();
        String publica = E.encodeToString(CifraWebPush.bruta((ECPublicKey) vapid.getPublic()));
        String privada = E.encodeToString(fixo(((ECPrivateKey) vapid.getPrivate()).getS()));
        var agora = Instant.parse("2026-12-22T12:00:00Z");
        var push = new WebPushVapid(publica, privada, "https://app.dateca.test", Clock.fixed(agora, ZoneOffset.UTC));
        assertThat(push.chavePublica()).contains(publica);

        String jwt = push.jwt(URI.create("https://fcm.googleapis.com/fcm/send/abc"));
        assertThat(push.jwt(URI.create("https://fcm.googleapis.com/fcm/send/outro"))).as("reaproveitado por serviço").isEqualTo(jwt);
        String[] partes = jwt.split("\\.");
        assertThat(new String(D.decode(partes[1]), StandardCharsets.UTF_8)).isEqualTo(
                "{\"aud\":\"https://fcm.googleapis.com\",\"exp\":" + agora.plusSeconds(12 * 3600).getEpochSecond()
                        + ",\"sub\":\"https://app.dateca.test\"}");
        var verificacao = Signature.getInstance("SHA256withECDSAinP1363Format");
        verificacao.initVerify(vapid.getPublic());
        verificacao.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verificacao.verify(D.decode(partes[2]))).isTrue();

        String outraPublica = E.encodeToString(CifraWebPush.bruta((ECPublicKey) par().getPublic()));
        assertThat(new WebPushVapid(outraPublica, privada, "https://x", Clock.systemUTC()).chavePublica())
                .as("par que não confere desliga o push").isEmpty();
        assertThat(new WebPushVapid("", "", "https://x", Clock.systemUTC()).chavePublica()).isEmpty();
    }

    private static KeyPair par() throws Exception {
        var gerador = KeyPairGenerator.getInstance("EC");
        gerador.initialize(new ECGenParameterSpec("secp256r1"));
        return gerador.generateKeyPair();
    }

    private static byte[] fixo(BigInteger valor) {
        byte[] bytes = valor.toByteArray();
        byte[] saida = new byte[32];
        int n = Math.min(32, bytes.length);
        System.arraycopy(bytes, bytes.length - n, saida, 32 - n, n);
        return saida;
    }
}
