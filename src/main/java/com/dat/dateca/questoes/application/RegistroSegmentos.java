package com.dat.dateca.questoes.application;

import com.dat.dateca.questoes.application.GestaoDeSegmentos.Evento;
import com.dat.dateca.questoes.domain.Segmento;

import java.util.List;
import java.util.Optional;

/** Persistência dos segmentos e do histórico deles. */
public interface RegistroSegmentos {
    List<Segmento> todos();

    /** Bloqueia o registro até o fim da transação. */
    Optional<Segmento> reservar(long id);

    /** @throws com.dat.dateca.questoes.domain.ConflitoDeSegmento se o nome já existe */
    Segmento criar(Segmento segmento);

    /** @throws com.dat.dateca.questoes.domain.ConflitoDeSegmento se o nome já existe */
    void salvar(Segmento segmento);

    /** @throws com.dat.dateca.questoes.domain.ConflitoDeSegmento se há conteúdo vinculado */
    void excluir(long id);

    void registrar(long segmento, long autor, String acao, String anterior, String posterior);

    List<Evento> historico(long segmento, int limite);
}
