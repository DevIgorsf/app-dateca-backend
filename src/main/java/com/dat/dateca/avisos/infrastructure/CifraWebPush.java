package com.dat.dateca.avisos.infrastructure;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;

/**
 * Cifra do conteúdo do Web Push (RFC 8291, codificação {@code aes128gcm} da RFC 8188) e conversão das chaves P-256
 * entre o formato bruto da web e o do JDK. Só a criptografia do próprio JDK: ECDH, HKDF com HMAC-SHA256 e AES-GCM.
 */
final class CifraWebPush {
    static final int REGISTRO = 4096;
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final ECParameterSpec P256 = curva();

    private CifraWebPush() {}

    /** Cifra com chave efêmera e sal novos. */
    static byte[] cifrar(byte[] conteudo, byte[] chaveDoNavegador, byte[] segredo) throws GeneralSecurityException {
        var gerador = KeyPairGenerator.getInstance("EC");
        gerador.initialize(new ECGenParameterSpec("secp256r1"), ALEATORIO);
        byte[] sal = new byte[16];
        ALEATORIO.nextBytes(sal);
        return cifrar(conteudo, chaveDoNavegador, segredo, gerador.generateKeyPair(), sal);
    }

    /** Corpo da requisição: cabeçalho (sal, tamanho do registro, chave efêmera) seguido do registro único cifrado. */
    static byte[] cifrar(byte[] conteudo, byte[] chaveDoNavegador, byte[] segredo, KeyPair efemera, byte[] sal)
            throws GeneralSecurityException {
        if (conteudo.length > REGISTRO - 17 - 86) throw new IllegalArgumentException("Conteúdo do push grande demais");
        byte[] publicaEfemera = bruta((ECPublicKey) efemera.getPublic());
        var acordo = KeyAgreement.getInstance("ECDH");
        acordo.init(efemera.getPrivate());
        acordo.doPhase(publica(chaveDoNavegador), true);
        byte[] compartilhado = acordo.generateSecret();

        byte[] infoChave = juntar("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), chaveDoNavegador, publicaEfemera);
        byte[] ikm = expandir(hmac(segredo, compartilhado), infoChave, 32);
        byte[] prk = hmac(sal, ikm);
        byte[] cek = expandir(prk, "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), 16);
        byte[] nonce = expandir(prk, "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), 12);

        var aes = Cipher.getInstance("AES/GCM/NoPadding");
        aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] cifrado = aes.doFinal(juntar(conteudo, new byte[]{2}));

        return ByteBuffer.allocate(16 + 4 + 1 + publicaEfemera.length + cifrado.length)
                .put(sal).putInt(REGISTRO).put((byte) publicaEfemera.length).put(publicaEfemera).put(cifrado).array();
    }

    static ECPublicKey publica(byte[] bruta) throws GeneralSecurityException {
        if (bruta.length != 65 || bruta[0] != 4) throw new GeneralSecurityException("Chave P-256 inválida");
        var ponto = new ECPoint(new BigInteger(1, Arrays.copyOfRange(bruta, 1, 33)),
                new BigInteger(1, Arrays.copyOfRange(bruta, 33, 65)));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(ponto, P256));
    }

    static ECPrivateKey privada(byte[] bruta) throws GeneralSecurityException {
        if (bruta.length != 32) throw new GeneralSecurityException("Chave privada P-256 inválida");
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, bruta), P256));
    }

    /** Formato não comprimido: 0x04, x e y com 32 bytes cada. */
    static byte[] bruta(ECPublicKey chave) {
        return juntar(new byte[]{4}, fixo(chave.getW().getAffineX()), fixo(chave.getW().getAffineY()));
    }

    static byte[] hmac(byte[] chave, byte[] dados) throws GeneralSecurityException {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(chave, "HmacSHA256"));
        return mac.doFinal(dados);
    }

    /** HKDF-Expand de um bloco, suficiente para até 32 bytes. */
    static byte[] expandir(byte[] prk, byte[] info, int tamanho) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(prk, juntar(info, new byte[]{1})), tamanho);
    }

    static byte[] juntar(byte[]... partes) {
        var saida = new ByteArrayOutputStream();
        for (byte[] parte : partes) saida.writeBytes(parte);
        return saida.toByteArray();
    }

    private static byte[] fixo(BigInteger valor) {
        byte[] bytes = valor.toByteArray();
        if (bytes.length == 32) return bytes;
        if (bytes.length > 32) return Arrays.copyOfRange(bytes, bytes.length - 32, bytes.length);
        byte[] completo = new byte[32];
        System.arraycopy(bytes, 0, completo, 32 - bytes.length, bytes.length);
        return completo;
    }

    private static ECParameterSpec curva() {
        try {
            var parametros = AlgorithmParameters.getInstance("EC");
            parametros.init(new ECGenParameterSpec("secp256r1"));
            return parametros.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("JDK sem a curva P-256", e);
        }
    }
}
