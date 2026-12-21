package com.dat.dateca.questoes.application;

import java.util.stream.Collectors;
import java.util.Set;
import com.dat.dateca.questoes.contracts.ConteudoDeSegmentos;
import com.dat.dateca.questoes.contracts.ConteudoDeSegmentos.Conteudo;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.questoes.domain.ConflitoDeSegmento;
import com.dat.dateca.questoes.domain.Segmento;
import com.dat.dateca.questoes.domain.Segmento.Situacao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Cadastro dos segmentos do banco de questões. Cada mudança fica no histórico com o autor. */
@Service
@RequiredArgsConstructor
@Transactional
public class GestaoDeSegmentos implements SegmentosDoBanco {
    static final int HISTORICO = 50;

    private final RegistroSegmentos registro;
    private final ConteudoDeSegmentos conteudo;

    public record Item(long id, String nome, String descricao, int ordem, Situacao situacao, long revisao,
                       long provas, long questoes) {}
    public record Edicao(String nome, String descricao, int ordem, Situacao situacao, long revisao) {}
    public record Evento(long autor, String acao, String anterior, String posterior, Instant data) {}

    @Transactional(readOnly = true)
    public List<Item> listar() {
        var totais = conteudo.porSegmento();
        return registro.todos().stream().map(s -> item(s, totais.getOrDefault(s.id(), Conteudo.VAZIO))).toList();
    }

    @Transactional(readOnly = true)
    public List<Evento> historico(long id) {
        return registro.historico(id, HISTORICO);
    }

    public Item criar(String nome, String descricao, int ordem, long autor) {
        var criado = registro.criar(Segmento.novo(nome, descricao, ordem));
        registro.registrar(criado.id(), autor, "CRIAR", "", criado.resumo());
        return item(criado, Conteudo.VAZIO);
    }

    /** @return vazio se o segmento não existe */
    public Optional<Item> editar(long id, Edicao e, long autor) {
        return registro.reservar(id).map(atual -> {
            var novo = atual.editar(e.nome(), e.descricao(), e.ordem(), e.situacao(), e.revisao());
            registro.salvar(novo);
            registro.registrar(id, autor, "EDITAR", atual.resumo(), novo.resumo());
            return item(novo, conteudo.porSegmento().getOrDefault(id, Conteudo.VAZIO));
        });
    }

    /** @return falso se o segmento não existe */
    public boolean excluir(long id, long autor) {
        var atual = registro.reservar(id);
        atual.ifPresent(s -> {
            if (id == PADRAO) throw new ConflitoDeSegmento(s.nome() + " recebe o conteúdo sem segmento definido e não pode ser excluído.");
            registro.excluir(id);
            registro.registrar(id, autor, "EXCLUIR", s.resumo(), "");
        });
        return atual.isPresent();
    }

    @Override
    public void exigirDisponivel(long segmento) {
        disponivel(segmento);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> liberados() {
        return registro.todos().stream().filter(s -> s.situacao() != Situacao.RASCUNHO).map(Segmento::id)
                .collect(Collectors.toSet());
    }

    @Override
    public void mudarProva(Mudanca m, long autor) {
        var destino = disponivel(m.para());
        String origem = registro.todos().stream().filter(s -> s.id() == m.de()).map(Segmento::nome).findFirst().orElseThrow();
        String prova = "\"" + m.titulo() + "\" (" + m.questoes() + (m.questoes() == 1 ? " questão)" : " questões)");
        registro.registrar(m.de(), autor, "PROVA_SAIU", "", prova + " foi para " + destino.nome());
        registro.registrar(m.para(), autor, "PROVA_ENTROU", "", prova + " veio de " + origem);
    }

    private Segmento disponivel(long id) {
        return registro.reservar(id).filter(s -> s.situacao() != Situacao.INATIVO)
                .orElseThrow(() -> new ConflitoDeSegmento("O segmento escolhido não está disponível. Escolha outro."));
    }

    private static Item item(Segmento s, Conteudo c) {
        return new Item(s.id(), s.nome(), s.descricao(), s.ordem(), s.situacao(), s.revisao(), c.provas(), c.questoes());
    }
}
