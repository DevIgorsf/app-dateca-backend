package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaForm;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestaoForm;
import com.dat.dateca.domain.prova.ProvaService;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.domain.simulado.BancoDeTreino;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Desafio rápido entre amigos, num toque: sorteia questões do banco oficial liberado e publica uma prova só para os
 * amigos do autor, com tempo e encerramento. Como ninguém escolheu as questões, o autor também responde, e o tempo
 * dele começa na criação. Os pontos ficam no ranking da prova, como em toda prova de aluno.
 */
@Service
@RequiredArgsConstructor
public class DesafioRapido {
    public static final Set<Integer> TAMANHOS = Set.of(5, 10);
    public static final int PADRAO = 5;
    static final int MINUTOS_POR_QUESTAO = 2;
    static final int DIAS_ABERTO = 7;
    private static final SecureRandom SORTEIO = new SecureRandom();

    public record Pedido(Integer questoes) {
    }

    public record Criado(UUID id, int questoes, int minutos, LocalDate encerramento) {
    }

    private final AlunosDaConta alunos;
    private final BancoDeTreino banco;
    private final SegmentosDoBanco segmentos;
    private final ProvaService provas;
    private final TentativasProva tentativas;
    private final Clock clock;

    @Transactional
    public Criado criar(ContaAutenticada conta, Pedido pedido) {
        UUID aluno = alunos.alunoDaConta(conta)
                .orElseThrow(() -> new ProvaAccessDeniedException("Apenas alunos criam desafios"));
        int tamanho = pedido == null || pedido.questoes() == null ? PADRAO : pedido.questoes();
        if (!TAMANHOS.contains(tamanho)) {
            throw new ProvaInvalidaException("O desafio rápido tem 5 ou 10 questões.");
        }
        List<UUID> sorteadas = sortear(aluno, tamanho);
        int minutos = tamanho * MINUTOS_POR_QUESTAO;
        LocalDate encerramento = LocalDate.now(clock).plusDays(DIAS_ABERTO);
        var questoes = sorteadas.stream()
                .map(id -> new ProvaQuestaoForm(null, null, null, null, null, null, null, null, id)).toList();
        var form = new ProvaForm("Desafio rápido · " + tamanho + " questões", null, "Banco geral",
                PointsEnum.REGULAR, null, questoes, null, null, encerramento, null, VisibilidadeProva.AMIGOS, null,
                minutos, false);
        UUID id = provas.criarSorteada(form, aluno);
        tentativas.iniciar(id, aluno);
        return new Criado(id, tamanho, minutos, encerramento);
    }

    /** Uma questão por chave, fora as que o aluno ainda vai encontrar numa prova protegida. */
    private List<UUID> sortear(UUID aluno, int tamanho) {
        var protegidas = banco.protegidas(aluno, LocalDateTime.now(clock));
        var candidatas = new ArrayList<>(banco.questoes(segmentos.liberados()));
        Collections.shuffle(candidatas, SORTEIO);
        var chaves = new HashSet<UUID>();
        List<UUID> escolhidas = new ArrayList<>();
        for (var questao : candidatas) {
            if (escolhidas.size() == tamanho) break;
            if (protegidas.contains(questao.chave()) || !chaves.add(questao.chave())) continue;
            escolhidas.add(questao.id());
        }
        if (escolhidas.size() < tamanho) {
            throw new ProvaInvalidaException("O banco ainda não tem questões suficientes para o desafio.");
        }
        return escolhidas;
    }
}
