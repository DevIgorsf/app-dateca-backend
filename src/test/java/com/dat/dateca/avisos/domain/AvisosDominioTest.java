package com.dat.dateca.avisos.domain;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvisosDominioTest {
    private static final String CHAVE = Base64.getUrlEncoder().withoutPadding().encodeToString(chave());
    private static final String SEGREDO = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

    @Test
    void preferenciasSoSilenciamOpcionaisDoProprioPublico() {
        var aluno = new Destinatario.Aluno(UUID.randomUUID());
        var p = Preferencias.de(aluno, Set.of(Categoria.DUELO_CONVITE, Categoria.PROVA_PRAZO, Categoria.CONVITE_ACEITO));
        assertThat(p.silenciadas()).as("obrigatória e de outro público são ignoradas").containsExactly(Categoria.DUELO_CONVITE);
        assertThat(p.recebe(Categoria.DUELO_CONVITE)).isFalse();
        assertThat(p.recebe(Categoria.PROVA_PRAZO)).isTrue();
        assertThat(p.alterar(Categoria.DUELO_CONVITE, true).silenciadas()).isEmpty();
        assertThat(p.alterar(Categoria.PROVA_PRAZO, true)).isEqualTo(p);
        assertThatThrownBy(() -> p.alterar(Categoria.REVISAO_PUBLICADA, false)).isInstanceOf(AvisoInvalido.class);
        assertThatThrownBy(() -> p.alterar(Categoria.FACULDADE_SUGERIDA, false)).isInstanceOf(AvisoInvalido.class);
        assertThat(Preferencias.de(new Destinatario.Conta(1), Set.of()).itens()).extracting(Preferencias.Item::categoria)
                .allMatch(c -> c.publico() == Categoria.Publico.PAINEL)
                .contains(Categoria.DENUNCIA_DE_PROVA, Categoria.RESPOSTAS_NA_APLICACAO);
    }

    @Test
    void pushSoNasCategoriasUrgentesDoAluno() {
        assertThat(Categoria.values()).filteredOn(Categoria::push)
                .containsExactlyInAnyOrder(Categoria.PROVA_PRAZO, Categoria.DUELO_CONVITE);
    }

    @Test
    void novaEncurtaTextoDigitadoERecusaLinkForaDoApp() {
        var nova = new Notificacao.Nova(Categoria.DUELO_CONVITE, " Título ", "x".repeat(600), "/client/duelo", "k");
        assertThat(nova.titulo()).isEqualTo("Título");
        assertThat(nova.mensagem()).hasSize(Notificacao.Nova.MENSAGEM).endsWith("…");
        assertThatThrownBy(() -> new Notificacao.Nova(Categoria.DUELO_CONVITE, "t", "m", "https://fora.com", "k"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Notificacao.Nova(Categoria.DUELO_CONVITE, "t", " ", null, "k"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inscricaoSoDeServicosDePushConhecidos() {
        assertThat(new InscricaoPush("https://fcm.googleapis.com/fcm/send/abc", CHAVE, SEGREDO).chavePublica()).hasSize(65);
        assertThat(new InscricaoPush("https://web.push.apple.com/QGz", CHAVE + "==", SEGREDO).p256dh()).isEqualTo(CHAVE);
        assertThat(new InscricaoPush("https://wns2-par02p.notify.windows.com/w/?token=1", CHAVE, SEGREDO).segredo()).hasSize(16);
        for (String endereco : new String[]{"http://fcm.googleapis.com/x", "https://evil.com/fcm.googleapis.com",
                "https://fcm.googleapis.com.evil.com/x", "https://user@fcm.googleapis.com/x",
                "https://fcm.googleapis.com:8443/x", "https://localhost/x"})
            assertThatThrownBy(() -> new InscricaoPush(endereco, CHAVE, SEGREDO)).as(endereco).isInstanceOf(AvisoInvalido.class);
        assertThatThrownBy(() -> new InscricaoPush("https://fcm.googleapis.com/x", SEGREDO, SEGREDO))
                .isInstanceOf(AvisoInvalido.class);
        assertThatThrownBy(() -> new InscricaoPush("https://fcm.googleapis.com/x", CHAVE, CHAVE))
                .isInstanceOf(AvisoInvalido.class);
        assertThatThrownBy(() -> new InscricaoPush("https://fcm.googleapis.com/x", "não é base64", SEGREDO))
                .isInstanceOf(AvisoInvalido.class);
    }

    private static byte[] chave() {
        var chave = new byte[65];
        chave[0] = 4;
        return chave;
    }
}
