package com.dat.dateca.acesso.application;

import com.dat.dateca.acesso.domain.Concessao;
import com.dat.dateca.acesso.domain.Plano;
import com.dat.dateca.acesso.domain.Publico;

import java.time.Instant;
import java.util.*;

/** Catálogo, contas comerciais, concessões e histórico do módulo Acesso. */
public interface RegistroAcessos {
    List<Plano> planos();

    Optional<Plano> reservarPlano(long id);

    Plano gratuito(Publico publico);

    /** @return o plano com o id gravado */
    Plano criar(Plano plano);

    void salvar(Plano plano);

    /** Recusa, com conflito, o plano que já foi concedido a alguma conta. */
    void excluir(long plano);

    /** Nome de cada segmento do banco. */
    Map<Long, String> segmentos();

    /** Papel gravado na conta de login, se ela existe. */
    Optional<String> papel(long usuario);

    /** Cria a conta comercial, se ainda não existe, e a reserva até o fim da transação. */
    Conta garantirConta(long usuario, Publico publico);

    /** Todas as contas de aluno e de professor, com ou sem conta comercial. */
    Map<Publico, Long> contasPorPublico();

    List<Concessao> concessoes(long usuario);

    /** Concessões vigentes em {@code agora}, por conta, das contas do público. */
    Map<Long, List<Concessao>> vigentes(Publico publico, Instant agora);

    long conceder(Concessao concessao);

    void revogar(long concessao, Instant em, long autor, String motivo);

    void registrar(Alvo alvo, long id, long autor, String acao, String anterior, String posterior);

    List<Evento> historico(Alvo alvo, long id, int limite);

    enum Alvo { PLANO, CONTA }

    record Conta(long usuario, Publico publico, Instant criadaEm) {}

    record Evento(long autor, String acao, String anterior, String posterior, Instant data) {}
}
