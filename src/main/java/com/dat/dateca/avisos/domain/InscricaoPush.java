package com.dat.dateca.avisos.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Aparelho que aceitou notificações (Web Push). {@code p256dh} é a chave pública P-256 do navegador e {@code auth} o
 * segredo de autenticação, ambos em base64url, como o navegador entrega em {@code PushSubscription.toJSON()}.
 */
public record InscricaoPush(String endpoint, String p256dh, String auth) {
    public static final int ENDPOINT = 500;
    /**
     * Serviços de push dos navegadores. O servidor só envia para eles: um endereço qualquer faria a API chamar sites
     * escolhidos por quem se inscreve.
     */
    public static final List<String> SERVICOS = List.of("fcm.googleapis.com", "android.googleapis.com",
            "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    public InscricaoPush {
        if (endpoint == null || endpoint.isBlank() || endpoint.length() > ENDPOINT || !endpoint.startsWith("https://")
                || !endpoint.chars().allMatch(c -> c > 32 && c < 127) || !deServicoConhecido(endpoint))
            throw new AvisoInvalido("Endereço de notificação do navegador inválido.");
        p256dh = chave(p256dh, 65, "chave do navegador");
        if (Base64.getUrlDecoder().decode(p256dh)[0] != 0x04)
            throw new AvisoInvalido("Chave do navegador inválida.");
        auth = chave(auth, 16, "segredo do navegador");
    }

    public byte[] chavePublica() {
        return Base64.getUrlDecoder().decode(p256dh);
    }

    public byte[] segredo() {
        return Base64.getUrlDecoder().decode(auth);
    }

    private static boolean deServicoConhecido(String endpoint) {
        final String host;
        try {
            var uri = new URI(endpoint);
            if (uri.getUserInfo() != null || uri.getPort() != -1 && uri.getPort() != 443) return false;
            host = uri.getHost();
        } catch (URISyntaxException invalido) {
            return false;
        }
        if (host == null) return false;
        String nome = host.toLowerCase(Locale.ROOT);
        return SERVICOS.stream().anyMatch(s -> nome.equals(s) || nome.endsWith("." + s));
    }

    private static String chave(String valor, int bytes, String nome) {
        if (valor == null) throw new AvisoInvalido("Falta a " + nome + ".");
        String limpo = valor.strip().replace('+', '-').replace('/', '_').replace("=", "");
        try {
            if (Base64.getUrlDecoder().decode(limpo).length == bytes) return limpo;
        } catch (IllegalArgumentException invalida) {
            // cai na recusa abaixo
        }
        throw new AvisoInvalido(Character.toUpperCase(nome.charAt(0)) + nome.substring(1) + " inválida.");
    }
}
