package com.dat.dateca.suporte.application;

import com.dat.dateca.academico.contracts.VinculosAcademicos;
import com.dat.dateca.auditoria.contracts.EventoSuporte;
import com.dat.dateca.auditoria.contracts.HistoricoSuporte;
import com.dat.dateca.identidade.contracts.*;
import com.dat.dateca.suporte.application.FichaConta.Evento;
import com.dat.dateca.suporte.application.FichaConta.Ficha;
import com.dat.dateca.suporte.domain.ConflitoAtendimento;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static com.dat.dateca.suporte.domain.Atendimento.*;

/** Orquestra o atendimento: Identidade aplica a ação, Acadêmico confirma o vínculo e Auditoria registra. */
@Service
@RequiredArgsConstructor
public class AtendimentoContas {
    static final int HISTORICO = 50;

    private final AcessoContas acesso;
    private final VinculosAcademicos vinculos;
    private final HistoricoSuporte historico;
    private final BuscaContas busca;

    public record Comando(long contaId, long autorId, AcaoAcesso acao, String motivo, long revisao,
                          String correlacao) {}

    @Transactional(readOnly = true)
    public List<FichaConta.Conta> buscar(String termo, Papel perfil, FichaConta.Situacao situacao, int pagina) {
        return busca.buscar(termo, perfil, situacao, pagina);
    }

    @Transactional(readOnly = true)
    public Optional<Ficha> ficha(long contaId) {
        return busca.porId(contaId).map(conta -> new Ficha(conta,
                conta.situacao() == FichaConta.Situacao.BLOQUEADA
                        ? historico.motivoDoUltimoBloqueio(contaId).orElse(null) : null,
                historico.recentes(contaId, HISTORICO).stream().map(r -> new Evento(r.evento().autor(),
                        r.evento().acao(), r.evento().motivo(), r.evento().anterior(), r.evento().posterior(),
                        r.data(), r.evento().correlacao())).toList()));
    }

    @Transactional
    public Ficha aplicar(Comando comando) {
        if (comando.autorId() == comando.contaId()) throw new AcessoNegado();
        var conta = acesso.reservar(comando.contaId());
        var perfil = perfil(conta.papel());
        var vinculo = vinculos.daConta(conta.contaId(), perfil);
        conferir(conta, vinculo, comando.revisao());
        String motivo = motivo(comando.motivo());
        String destino = null;
        if (comando.acao() == AcaoAcesso.CONVIDAR || comando.acao() == AcaoAcesso.RECUPERAR) {
            String exibido = mascarar(vinculo.email());
            if (exibido == null) throw new ConflitoAtendimento("Confira o e-mail cadastrado.");
            destino = vinculos.emailParaEnvio(conta.contaId(), perfil).orElse(null);
            if (!exibido.equals(mascarar(destino)))
                throw new ConflitoAtendimento("Atualize a ficha e confirme o e-mail.");
        }
        var transicao = acesso.aplicar(new PedidoAcesso(conta.contaId(), comando.autorId(), comando.acao(), destino));
        historico.registrar(new EventoSuporte(conta.contaId(), comando.autorId(), comando.acao().name(), motivo,
                estado(transicao.anterior()), estado(transicao.posterior()) + transicao.efeito(),
                comando.correlacao()));
        return ficha(conta.contaId()).orElseThrow();
    }
}
