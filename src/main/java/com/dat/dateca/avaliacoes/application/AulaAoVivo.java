package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.academico.contracts.TurmaDocente;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.avaliacoes.application.RegistroAoVivo.Aula;
import com.dat.dateca.avaliacoes.application.RegistroAoVivo.Fase;
import com.dat.dateca.avaliacoes.application.RegistroAoVivo.Resposta;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.shared.storage.FileStoragePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Aula ao vivo: o professor projeta uma prova aplicada à turma, uma questão por vez, e os convocados respondem no
 * celular. Cada questão tem a fase de pergunta e a de resultado, com o gabarito, as marcações e o placar. Ao encerrar,
 * as respostas de cada aluno viram a entrega dele na prova, com relatório, desempenho e caderno de erros.
 * As telas acompanham por consulta periódica.
 */
@Service
@RequiredArgsConstructor
public class AulaAoVivo {
    /** O aluno ainda vê o placar final por este tempo depois do encerramento. */
    static final Duration PLACAR_FINAL = Duration.ofMinutes(15);
    static final int PONTOS_MAXIMOS = 1000;
    static final int PONTOS_MINIMOS = 500;
    /** Pontos perdidos por segundo de espera num acerto, até o mínimo. */
    static final int PERDA_POR_SEGUNDO = 10;
    static final int PLACAR_DO_PROFESSOR = 10;
    static final int PLACAR_DO_ALUNO = 5;

    public record Alternativa(char letra, String texto, List<String> imagens, Integer marcacoes, Boolean correta) {
    }

    public record Questao(UUID id, int numero, String enunciado, List<String> imagens, List<Alternativa> alternativas) {
    }

    public record Colocacao(int posicao, String nome, int pontos, int acertos, boolean voce) {
    }

    /**
     * Tela projetada. Na pergunta, as alternativas vêm sem marcações nem gabarito. {@code registradas} só vem na
     * resposta do encerramento: quantas entregas foram gravadas.
     */
    public record Painel(UUID id, String titulo, String turma, int numero, int total, Fase fase,
                         LocalDateTime faseDesde, Questao questao, int responderam, int convocados, Character gabarito,
                         List<Colocacao> placar, Integer registradas) {
    }

    /** Tela do aluno. O placar vem no resultado e no encerramento, com a posição dele. */
    public record ParaAluno(UUID id, String titulo, String turma, int numero, int total, Fase fase, Questao questao,
                            Character minhaResposta, Character gabarito, Boolean acertou, int meusPontos,
                            Integer minhaPosicao, List<Colocacao> placar) {
    }

    public record Avanco(int numero) {
    }

    private final Turmas turmas;
    private final RegistroAplicacoes aplicacoes;
    private final RegistroAoVivo registro;
    private final PerfisDeAlunos perfis;
    private final AlunosDaConta alunos;
    private final TentativasProva tentativas;
    private final FileStoragePort storage;
    private final Clock clock;

    @Transactional
    public Painel iniciar(ContaAutenticada conta, UUID turma, UUID provaId) {
        TurmaDocente t = turmas.reservarAtiva(conta, turma);
        if (provaId == null || !aplicacoes.aplicada(provaId, turma)) {
            throw new ProvaAccessDeniedException("A prova não foi aplicada nesta turma.");
        }
        Prova prova = aplicacoes.prova(provaId).orElseThrow(ProvaAccessDeniedException::new);
        if (prova.getQuestoes().isEmpty()) throw new ProvaInvalidaException("A prova não tem questões.");
        if (prova.getDuracaoMinutos() != null || prova.isGabaritoAoFinal()) {
            throw new ProvaInvalidaException("A aula ao vivo usa provas sem cronômetro e sem modo prova.");
        }
        if ("Encerrado".equals(prova.getStatusCalculado(clock))) {
            throw new ProvaConflitoException("Esta aplicação já encerrou.");
        }
        LocalDateTime agora = LocalDateTime.now(clock);
        Aula aula = new Aula(UUID.randomUUID(), turma, provaId, conta.contaId(), 0, Fase.PERGUNTA, agora, agora, null);
        if (!registro.abrir(aula)) {
            throw new ProvaConflitoException("Esta turma já tem uma aula ao vivo. Encerre-a antes de começar outra.");
        }
        return painel(aula, prova, t, null);
    }

    @Transactional
    public Optional<Painel> atual(ContaAutenticada conta, UUID turma) {
        TurmaDocente t = turmas.reservar(conta, turma);
        return registro.aberta(turma).map(a -> painel(a, prova(a), t, null));
    }

    /** Mostra o resultado da questão {@code numero}. Repetir o pedido não muda nada. */
    @Transactional
    public Painel revelar(ContaAutenticada conta, UUID turma, Avanco avanco) {
        TurmaDocente t = turmas.reservar(conta, turma);
        Aula aula = aberta(turma);
        if (aula.fase() == Fase.PERGUNTA && aula.questao() + 1 == avanco.numero()) {
            registro.avancar(aula.id(), aula.questao(), Fase.RESULTADO, LocalDateTime.now(clock));
            aula = registro.aula(aula.id()).orElseThrow();
        }
        return painel(aula, prova(aula), t, null);
    }

    /** Passa da questão {@code numero}, já com o resultado à mostra, para a seguinte. Repetir o pedido não muda nada. */
    @Transactional
    public Painel proxima(ContaAutenticada conta, UUID turma, Avanco avanco) {
        TurmaDocente t = turmas.reservar(conta, turma);
        Aula aula = aberta(turma);
        Prova prova = prova(aula);
        if (aula.questao() + 1 == avanco.numero()) {
            if (aula.fase() != Fase.RESULTADO) throw new ProvaConflitoException("Mostre o resultado antes de seguir.");
            if (avanco.numero() >= prova.getQuestoes().size()) {
                throw new ProvaConflitoException("Esta é a última questão. Encerre a aula para ver o placar final.");
            }
            registro.avancar(aula.id(), aula.questao() + 1, Fase.PERGUNTA, LocalDateTime.now(clock));
            aula = registro.aula(aula.id()).orElseThrow();
        }
        return painel(aula, prova, t, null);
    }

    /** Encerra e grava a entrega de cada aluno que respondeu pelo menos uma questão e ainda não tinha entregado. */
    @Transactional
    public Painel encerrar(ContaAutenticada conta, UUID turma) {
        TurmaDocente t = turmas.reservar(conta, turma);
        Aula aula = aberta(turma);
        Prova prova = prova(aula);
        registro.avancar(aula.id(), aula.questao(), Fase.ENCERRADA, LocalDateTime.now(clock));
        Map<UUID, Map<UUID, Character>> porAluno = new LinkedHashMap<>();
        for (Resposta r : registro.respostas(aula.id())) {
            porAluno.computeIfAbsent(r.aluno(), k -> new HashMap<>()).put(r.questao(), r.alternativa());
        }
        var convocados = aplicacoes.destinatarios(prova.getId());
        int registradas = 0;
        for (var entrada : porAluno.entrySet()) {
            if (convocados.contains(entrada.getKey())
                    && tentativas.registrarAoVivo(prova.getId(), entrada.getKey(), entrada.getValue())) {
                registradas++;
            }
        }
        return painel(registro.aula(aula.id()).orElseThrow(), prova, t, registradas);
    }

    /** A aula das turmas do aluno, aberta ou encerrada há pouco, se ele estiver convocado para a prova. */
    @Transactional(readOnly = true)
    public Optional<ParaAluno> doAluno(ContaAutenticada conta) {
        UUID aluno = alunos.idDoAluno(conta);
        if (aluno == null) throw new ProvaAccessDeniedException("A aula ao vivo é para alunos.");
        Map<UUID, String> minhas = new HashMap<>();
        turmas.doAluno(aluno).forEach(t -> minhas.put(t.id(), t.nome()));
        return registro.recente(minhas.keySet(), LocalDateTime.now(clock).minus(PLACAR_FINAL))
                .filter(a -> aplicacoes.destinatarios(a.prova()).contains(aluno))
                .map(a -> paraAluno(a, prova(a), minhas.get(a.turma()), aluno));
    }

    /**
     * Resposta à questão em pergunta. Acerto vale de 1000 a 500 pontos, menos quanto mais o aluno demora.
     *
     * @param alternativa letra como aparece na aula, que não embaralha
     */
    @Transactional
    public ParaAluno responder(ContaAutenticada conta, UUID aulaId, UUID questao, Character alternativa) {
        UUID aluno = alunos.idDoAluno(conta);
        if (aluno == null) throw new ProvaAccessDeniedException("A aula ao vivo é para alunos.");
        Aula aula = registro.travar(aulaId).orElseThrow(ProvaAccessDeniedException::new);
        var turma = turmas.doAluno(aluno).stream().filter(t -> t.id().equals(aula.turma())).findFirst()
                .orElseThrow(ProvaAccessDeniedException::new);
        if (!aplicacoes.destinatarios(aula.prova()).contains(aluno)) throw new ProvaAccessDeniedException();
        Prova prova = prova(aula);
        ProvaQuestao atual = prova.getQuestoes().get(aula.questao());
        if (aula.fase() != Fase.PERGUNTA || !atual.getId().equals(questao)) {
            throw new ProvaConflitoException("Esta questão já foi encerrada.");
        }
        if (alternativa == null || !atual.possuiAlternativa(Character.toUpperCase(alternativa))) {
            throw new ProvaInvalidaException("Selecione uma alternativa válida.");
        }
        char letra = Character.toUpperCase(alternativa);
        LocalDateTime agora = LocalDateTime.now(clock);
        boolean acertou = atual.acertou(letra);
        long segundos = Math.max(0, Duration.between(aula.faseDesde(), agora).toSeconds());
        int pontos = acertou ? (int) Math.max(PONTOS_MINIMOS, PONTOS_MAXIMOS - segundos * PERDA_POR_SEGUNDO) : 0;
        if (!registro.responder(aula.id(), new Resposta(aluno, questao, letra, acertou, pontos), agora)) {
            throw new ProvaConflitoException("Você já respondeu esta questão.");
        }
        return paraAluno(aula, prova, turma.nome(), aluno);
    }

    private Aula aberta(UUID turma) {
        return registro.travarAberta(turma)
                .orElseThrow(() -> new ProvaConflitoException("A aula ao vivo desta turma já foi encerrada."));
    }

    private Prova prova(Aula aula) {
        return aplicacoes.prova(aula.prova()).orElseThrow(ProvaAccessDeniedException::new);
    }

    private Painel painel(Aula aula, Prova prova, TurmaDocente turma, Integer registradas) {
        List<Resposta> respostas = registro.respostas(aula.id());
        ProvaQuestao atual = prova.getQuestoes().get(aula.questao());
        List<Resposta> daQuestao = respostas.stream().filter(r -> r.questao().equals(atual.getId())).toList();
        boolean revelada = aula.fase() != Fase.PERGUNTA;
        return new Painel(aula.id(), prova.getTitulo(), turma.nome(), aula.questao() + 1, prova.getQuestoes().size(),
                aula.fase(), aula.faseDesde(), aula.fase() == Fase.ENCERRADA ? null : questao(atual, aula, daQuestao, revelada),
                daQuestao.size(), aplicacoes.destinatarios(prova.getId()).size(),
                revelada ? atual.getCorrectAnswer() : null,
                revelada ? placar(respostas, null).stream().limit(PLACAR_DO_PROFESSOR).toList() : List.of(),
                registradas);
    }

    private ParaAluno paraAluno(Aula aula, Prova prova, String turma, UUID aluno) {
        List<Resposta> respostas = registro.respostas(aula.id());
        ProvaQuestao atual = prova.getQuestoes().get(aula.questao());
        Resposta minha = respostas.stream()
                .filter(r -> r.aluno().equals(aluno) && r.questao().equals(atual.getId())).findFirst().orElse(null);
        boolean revelada = aula.fase() != Fase.PERGUNTA;
        int meusPontos = respostas.stream().filter(r -> r.aluno().equals(aluno)).mapToInt(Resposta::pontos).sum();
        List<Colocacao> placar = revelada ? placar(respostas, aluno) : List.of();
        Integer posicao = placar.stream().filter(Colocacao::voce).map(Colocacao::posicao).findFirst().orElse(null);
        return new ParaAluno(aula.id(), prova.getTitulo(), turma, aula.questao() + 1, prova.getQuestoes().size(),
                aula.fase(), aula.fase() == Fase.ENCERRADA ? null : questao(atual, aula, List.of(), false),
                minha == null ? null : minha.alternativa(), revelada ? atual.getCorrectAnswer() : null,
                revelada && minha != null ? minha.acertou() : null, meusPontos, posicao,
                placar.stream().limit(PLACAR_DO_ALUNO).toList());
    }

    /** Marcações e gabarito só depois de revelada. As alternativas seguem a ordem original. */
    private Questao questao(ProvaQuestao q, Aula aula, List<Resposta> respostas, boolean revelada) {
        var exibida = ProvaQuestaoAlunoDTO.de(q, storage);
        Map<Character, Integer> marcacoes = new HashMap<>();
        respostas.forEach(r -> marcacoes.merge(r.alternativa(), 1, Integer::sum));
        List<Alternativa> alternativas = new ArrayList<>();
        for (char letra = 'A'; letra <= 'E'; letra++) {
            String texto = q.alternativa(letra);
            List<String> imagens = exibida.imagensAlternativas().getOrDefault(letra, List.of());
            if ((texto == null || texto.isBlank()) && imagens.isEmpty()) continue;
            alternativas.add(new Alternativa(letra, texto, imagens,
                    revelada ? marcacoes.getOrDefault(letra, 0) : null, revelada ? q.acertou(letra) : null));
        }
        return new Questao(q.getId(), aula.questao() + 1, q.getStatement(), exibida.imagens(), alternativas);
    }

    /** Quem saiu dos rankings fica fora do placar, menos para si mesmo. */
    private List<Colocacao> placar(List<Resposta> respostas, UUID atual) {
        Map<UUID, int[]> somas = new LinkedHashMap<>();
        for (Resposta r : respostas) {
            int[] s = somas.computeIfAbsent(r.aluno(), k -> new int[2]);
            s[0] += r.pontos();
            if (r.acertou()) s[1]++;
        }
        List<UUID> visiveis = perfis.visiveisNoRanking(somas.keySet(), atual);
        Map<UUID, String> nomes = perfis.nomes(visiveis);
        List<UUID> ordem = visiveis.stream().sorted(Comparator.comparingInt((UUID id) -> somas.get(id)[0]).reversed()
                .thenComparing(Comparator.comparingInt((UUID id) -> somas.get(id)[1]).reversed())
                .thenComparing(id -> nomes.getOrDefault(id, ""))).toList();
        List<Colocacao> placar = new ArrayList<>();
        for (int i = 0; i < ordem.size(); i++) {
            UUID id = ordem.get(i);
            placar.add(new Colocacao(i + 1, nomes.getOrDefault(id, "Aluno"), somas.get(id)[0], somas.get(id)[1],
                    id.equals(atual)));
        }
        return placar;
    }
}
