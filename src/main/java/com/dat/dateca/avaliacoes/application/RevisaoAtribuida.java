package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.simulado.BancoDeTreino;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.Classificacoes;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Revisão atribuída: do relatório de uma prova aplicada à turma, o professor escolhe um tópico e manda questões do
 * banco sobre ele só para quem errou ou deixou em branco alguma questão desse tópico. A revisão é uma nova aplicação
 * da turma, sem cronômetro, com gabarito na entrega e uma semana para responder.
 */
@Service
@RequiredArgsConstructor
public class RevisaoAtribuida {
    public static final Set<Integer> TAMANHOS = Set.of(5, 10);
    public static final int PADRAO = 10;
    static final int DIAS_PARA_RESPONDER = 7;
    private static final String SEM_TOPICO = "Sem tópico";
    private static final SecureRandom SORTEIO = new SecureRandom();

    /**
     * @param erros        respostas erradas ou em branco nas entregas
     * @param alunos       quem errou ao menos uma questão do tópico e continua na turma
     * @param disponiveis  outras questões do tópico no banco, que a revisão pode usar
     */
    public record Topico(String topico, int questoes, int respostas, int erros, Double taxaErro, int alunos,
                         int disponiveis) {
    }

    public record Analise(UUID prova, String titulo, int entregas, List<Topico> topicos) {
    }

    public record Pedido(@NotBlank String topico, Integer questoes) {
    }

    public record Enviada(UUID id, String titulo, int questoes, int alunos) {
    }

    private record Leitura(Prova prova, Map<String, List<ProvaQuestao>> porTopico, Map<String, Set<UUID>> erraram,
                           Map<String, int[]> contagem, int entregas) {
    }

    private final Turmas turmas;
    private final RegistroAplicacoes registro;
    private final Classificacoes classificacoes;
    private final BancoDeTreino banco;
    private final SegmentosDoBanco segmentos;
    private final MontagemProvaService montagem;
    private final Convocacoes convocacoes;
    private final Clock clock;

    /** Tópicos da prova, do mais errado para o menos errado. Questões sem classificação ficam de fora. */
    @Transactional(readOnly = true)
    public Analise topicos(ContaAutenticada conta, UUID turma, UUID prova) {
        turmas.reservar(conta, turma);
        var leitura = ler(turma, prova);
        var matriculados = matriculados(turma);
        var disponiveis = disponiveis(leitura);
        List<Topico> topicos = new ArrayList<>();
        leitura.porTopico().forEach((topico, questoes) -> {
            int[] c = leitura.contagem().get(topico);
            var alunos = new HashSet<>(leitura.erraram().getOrDefault(topico, Set.of()));
            alunos.retainAll(matriculados);
            topicos.add(new Topico(topico, questoes.size(), c[0], c[1],
                    c[0] == 0 ? null : Math.round(c[1] * 1000.0 / c[0]) / 10.0, alunos.size(),
                    disponiveis.getOrDefault(topico, List.of()).size()));
        });
        topicos.sort(Comparator.comparing(Topico::taxaErro, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Comparator.comparingInt(Topico::erros).reversed())
                .thenComparing(Topico::topico));
        return new Analise(prova, leitura.prova().getTitulo(), leitura.entregas(), topicos);
    }

    @Transactional
    public Enviada enviar(ContaAutenticada conta, UUID turma, UUID prova, Pedido pedido) {
        turmas.reservarAtiva(conta, turma);
        int tamanho = pedido.questoes() == null ? PADRAO : pedido.questoes();
        if (!TAMANHOS.contains(tamanho)) throw new ProvaInvalidaException("A revisão tem 5 ou 10 questões.");
        var leitura = ler(turma, prova);
        String topico = pedido.topico().trim();
        if (!leitura.porTopico().containsKey(topico)) {
            throw new ProvaInvalidaException("Este tópico não está na prova.");
        }
        var destinatarios = new LinkedHashSet<>(leitura.erraram().getOrDefault(topico, Set.of()));
        destinatarios.retainAll(matriculados(turma));
        if (destinatarios.isEmpty()) {
            throw new ProvaInvalidaException("Ninguém da turma errou questões deste tópico.");
        }
        var candidatas = new ArrayList<>(disponiveis(leitura).getOrDefault(topico, List.of()));
        if (candidatas.isEmpty()) {
            throw new ProvaInvalidaException("O banco ainda não tem outras questões deste tópico.");
        }
        Collections.shuffle(candidatas, SORTEIO);
        var escolhidas = candidatas.subList(0, Math.min(tamanho, candidatas.size()));
        var origem = leitura.prova();
        String disciplina = classificacoes.atuais(escolhidas).values().stream()
                .map(Classificacoes.Classificacao::disciplina).filter(Objects::nonNull).findFirst()
                .orElse(origem.getDisciplina());
        String titulo = limitar("Revisão · " + topico);
        var montada = montagem.montarParaTurma(new MontagemProvaService.Pedido(titulo, limitar(disciplina),
                origem.getDificuldade(), null, null, LocalDate.now(clock).plusDays(DIAS_PARA_RESPONDER), false, false,
                escolhidas.stream().map(id -> new MontagemProvaService.Item(OrigemQuestao.PROVA, id.toString()))
                        .toList()), conta);
        registro.aplicar(montada.getId(), turma);
        for (UUID aluno : destinatarios) convocacoes.incluir(montada, aluno, conta.contaId());
        return new Enviada(montada.getId(), montada.getTitulo(), montada.getQuestoes().size(), destinatarios.size());
    }

    private Leitura ler(UUID turma, UUID id) {
        if (!registro.aplicada(id, turma)) throw new ProvaAccessDeniedException();
        Prova prova = registro.prova(id).orElseThrow(ProvaAccessDeniedException::new);
        var entregas = registro.acertos(id).keySet();
        Map<UUID, Map<UUID, Character>> marcadas = new HashMap<>();
        for (var m : registro.marcacoes(id)) {
            marcadas.computeIfAbsent(m.aluno(), a -> new HashMap<>()).put(m.questao(), m.alternativa());
        }
        var atuais = classificacoes.atuais(prova.getQuestoes().stream().map(ProvaQuestao::getId).toList());
        Map<String, List<ProvaQuestao>> porTopico = new LinkedHashMap<>();
        Map<String, Set<UUID>> erraram = new HashMap<>();
        Map<String, int[]> contagem = new HashMap<>();
        for (ProvaQuestao questao : prova.getQuestoes()) {
            var classificacao = atuais.get(questao.getId());
            String topico = classificacao == null ? null : rotulo(classificacao);
            if (topico == null || questao.isAnulada()) continue;
            porTopico.computeIfAbsent(topico, t -> new ArrayList<>()).add(questao);
            int[] c = contagem.computeIfAbsent(topico, t -> new int[2]);
            Character gabarito = questao.getCorrectAnswer() == null ? null
                    : Character.toUpperCase(questao.getCorrectAnswer());
            for (UUID aluno : entregas) {
                Character marcada = marcadas.getOrDefault(aluno, Map.of()).get(questao.getId());
                c[0]++;
                if (marcada == null || !marcada.equals(gabarito)) {
                    c[1]++;
                    erraram.computeIfAbsent(topico, t -> new HashSet<>()).add(aluno);
                }
            }
        }
        return new Leitura(prova, porTopico, erraram, contagem, entregas.size());
    }

    /** Questões do banco liberado por tópico, uma por questão de origem, fora as que já estão na prova. */
    private Map<String, List<UUID>> disponiveis(Leitura leitura) {
        var usadas = new HashSet<>(banco.chaves(leitura.prova().getQuestoes().stream().map(ProvaQuestao::getId)
                .toList()).values());
        var doBanco = banco.questoes(segmentos.liberados()).stream()
                .filter(q -> !usadas.contains(q.chave())).toList();
        if (doBanco.isEmpty()) return Map.of();
        var atuais = classificacoes.atuais(doBanco.stream().map(BancoDeTreino.Questao::id).toList());
        Map<String, List<UUID>> porTopico = new HashMap<>();
        Set<UUID> chaves = new HashSet<>();
        for (var questao : doBanco) {
            var classificacao = atuais.get(questao.id());
            String topico = classificacao == null ? null : rotulo(classificacao);
            if (topico == null || !leitura.porTopico().containsKey(topico) || !chaves.add(questao.chave())) continue;
            porTopico.computeIfAbsent(topico, t -> new ArrayList<>()).add(questao.id());
        }
        return porTopico;
    }

    private Set<UUID> matriculados(UUID turma) {
        Set<UUID> ids = new HashSet<>();
        for (AlunoDaTurma aluno : turmas.matriculados(turma)) ids.add(aluno.id());
        return ids;
    }

    /** O mesmo tópico do desempenho da turma. "Sem tópico" não serve para buscar questões no banco. */
    private static String rotulo(Classificacoes.Classificacao c) {
        String topico = c.topico() == null ? null : c.topico().trim();
        return topico == null || topico.isEmpty() || SEM_TOPICO.equals(topico) ? null : topico;
    }

    private static String limitar(String texto) {
        return texto.length() <= 255 ? texto : texto.substring(0, 255);
    }
}
