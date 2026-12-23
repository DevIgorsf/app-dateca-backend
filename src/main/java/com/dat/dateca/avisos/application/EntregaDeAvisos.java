package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.avisos.domain.Categoria;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.avisos.domain.Notificacao;
import com.dat.dateca.identidade.contracts.ContasPorPapel;
import com.dat.dateca.identidade.contracts.Papel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Entrega os avisos pedidos pelos outros módulos: confere o público da categoria, pula quem a silenciou e marca para o
 * celular as categorias de push, quando o servidor tem as chaves VAPID.
 */
@Service
@RequiredArgsConstructor
public class EntregaDeAvisos implements EnvioAvisos {
    private final RegistroNotificacoes notificacoes;
    private final RegistroPreferencias preferencias;
    private final EntregaPush push;
    private final ContasPorPapel papeis;
    private final Clock clock;

    @Override
    @Transactional
    public int enviar(Collection<UUID> alunos, Aviso aviso) {
        return gravar(alunos.stream().distinct().map(Destinatario.Aluno::new).toList(), nova(aviso, Categoria.Publico.ALUNO));
    }

    @Override
    @Transactional
    public int enviarATodos(UUID exceto, Aviso aviso) {
        var nova = nova(aviso, Categoria.Publico.ALUNO);
        return notificacoes.gravarParaTodosOsAlunos(exceto, nova, comPush(nova.categoria()), nova.categoria().opcional(),
                clock.instant());
    }

    @Override
    @Transactional
    public int enviarAsContas(Collection<Long> contas, Aviso aviso) {
        return gravar(contas.stream().distinct().map(Destinatario.Conta::new).toList(), nova(aviso, Categoria.Publico.PAINEL));
    }

    @Override
    @Transactional
    public int enviarAoPapel(Papel papel, Aviso aviso) {
        if (papel == Papel.STUDENT) throw new IllegalArgumentException("Avisos aos alunos usam enviar ou enviarATodos.");
        return enviarAsContas(papeis.contas(papel), aviso);
    }

    private int gravar(List<? extends Destinatario> destinatarios, Notificacao.Nova nova) {
        if (destinatarios.isEmpty()) return 0;
        Categoria categoria = nova.categoria();
        Set<Destinatario> fora = categoria.opcional() ? preferencias.silenciaram(destinatarios, categoria) : Set.of();
        boolean celular = comPush(categoria);
        Instant agora = clock.instant();
        int gravadas = 0;
        for (Destinatario d : destinatarios)
            if (!fora.contains(d)) gravadas += notificacoes.gravar(d, nova, celular, agora);
        return gravadas;
    }

    private boolean comPush(Categoria categoria) {
        return categoria.push() && push.chavePublica().isPresent();
    }

    private static Notificacao.Nova nova(Aviso aviso, Categoria.Publico publico) {
        Categoria categoria = Categoria.valueOf(aviso.categoria().name());
        if (categoria.publico() != publico)
            throw new IllegalArgumentException("A categoria " + categoria + " não é do público " + publico);
        return new Notificacao.Nova(categoria, aviso.titulo(), aviso.mensagem(), aviso.link(), aviso.chave());
    }
}
