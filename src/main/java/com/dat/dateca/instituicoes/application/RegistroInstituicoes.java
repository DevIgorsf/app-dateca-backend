package com.dat.dateca.instituicoes.application;

import com.dat.dateca.instituicoes.domain.Contrato;
import com.dat.dateca.instituicoes.domain.Instituicao;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Instituições, contratos e histórico do módulo Instituições. */
public interface RegistroInstituicoes {
    List<Instituicao> instituicoes();

    Optional<Instituicao> instituicao(long id);

    /** Lê e reserva a instituição até o fim da transação, para mudanças concorrentes não se sobreporem. */
    Optional<Instituicao> reservar(long id);

    /** @return a instituição com o id gravado. Recusa, com conflito, nome ou CNPJ já cadastrado. */
    Instituicao criar(Instituicao instituicao, long autor);

    void salvar(Instituicao instituicao);

    List<Contrato> contratos(long instituicao);

    /** Contratos de todas as instituições, para a lista. */
    List<Contrato> contratos();

    Contrato criar(Contrato contrato, long autor);

    void salvar(Contrato contrato);

    /** Nome de cada segmento do banco. */
    Map<Long, String> segmentos();

    void registrar(long instituicao, long autor, String acao, String anterior, String posterior);

    List<Evento> historico(long instituicao, int limite);

    record Evento(long autor, String acao, String anterior, String posterior, Instant data) {}
}
