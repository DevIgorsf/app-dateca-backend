package com.dat.dateca.gamificacao.application;

import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.gamificacao.application.RegistroDuelos.Duelo;
import com.dat.dateca.gamificacao.application.RegistroDuelos.Resposta;
import com.dat.dateca.gamificacao.application.RegistroDuelos.Situacao;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
import com.dat.dateca.questoes.contracts.QuizCompartilhado;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Duelo ao vivo entre dois amigos. Quem desafia escolhe o amigo e o tamanho; o amigo tem alguns minutos para aceitar.
 * Depois de uma contagem regressiva, os dois veem a mesma questão do quiz ao mesmo tempo e têm {@link #PERGUNTA} para
 * responder. A questão fecha quando os dois respondem ou o tempo acaba, e o resultado fica à mostra por
 * {@link #RESULTADO}. Um acerto vale de 1000 a 500 pontos, menos quanto mais o aluno demora; vence quem somar mais.
 * <p>
 * A linha do tempo não fica gravada: sai do início e das respostas, então as duas telas, por consulta periódica, chegam
 * sempre ao mesmo estado. Cada resposta também segue pelo quiz: entra no desempenho, no caderno e na sequência.
 */
@Service
@RequiredArgsConstructor
public class DueloAoVivo {
    public static final Set<Integer> TAMANHOS = Set.of(5, 10);
    static final int PADRAO = 5;
    static final Duration CONVITE = Duration.ofMinutes(5);
    static final Duration CONTAGEM = Duration.ofSeconds(5);
    static final Duration PERGUNTA = Duration.ofSeconds(20);
    static final Duration RESULTADO = Duration.ofSeconds(5);
    /** O resultado final continua aparecendo por este tempo. */
    static final Duration RECENTE = Duration.ofMinutes(10);
    static final int PONTOS_MAXIMOS = 1000;
    static final int PONTOS_MINIMOS = 500;
    /** Pontos perdidos por segundo de espera num acerto. Em 20 segundos, chega ao mínimo. */
    static final int PERDA_POR_SEGUNDO = 25;
    private static final SecureRandom SORTEIO = new SecureRandom();

    public enum Fase { CONVITE, CONTAGEM, PERGUNTA, RESULTADO, ENCERRADO, RECUSADO, CANCELADO, EXPIRADO }

    public enum Resultado { VITORIA, DERROTA, EMPATE }

    public record Pedido(UUID amigo, Integer questoes) {
    }

    public record Jogador(UUID id, String nome, int pontos, int acertos) {
    }

    /** Resultados dos duelos já terminados contra o mesmo amigo, do ponto de vista de quem consulta. */
    public record Confronto(int vitorias, int derrotas, int empates) {
    }

    /**
     * A tela de cada um. Na pergunta, os pontos não contam a questão atual, para ninguém saber antes se o outro
     * acertou. {@code restanteMs} é o tempo até a fase mudar, nulo quando o duelo acabou.
     */
    public record Tela(UUID id, Fase fase, boolean souDesafiante, Jogador voce, Jogador oponente, int total, int numero,
                       Long restanteMs, QuizCompartilhado.Questao questao, Character minhaResposta,
                       boolean oponenteRespondeu, Character gabarito, Boolean acertei, Boolean oponenteAcertou,
                       Resultado resultado, Confronto confronto) {
    }

    private final AlunosDaConta alunos;
    private final PerfisDeAlunos perfis;
    private final Amizades amizades;
    private final QuestoesDeProva questoesDeProva;
    private final QuizCompartilhado quiz;
    private final RegistroDuelos registro;
    private final EnvioAvisos avisos;
    private final Clock clock;

    @Transactional
    public Tela desafiar(ContaAutenticada conta, Pedido pedido) {
        UUID aluno = aluno(conta);
        UUID amigo = pedido == null ? null : pedido.amigo();
        if (amigo == null || amigo.equals(aluno) || !amizades.amigosDe(aluno).contains(amigo)) {
            throw new AcessoNegadoException("Só dá para duelar com amigos.");
        }
        int tamanho = pedido.questoes() == null ? PADRAO : pedido.questoes();
        if (!TAMANHOS.contains(tamanho)) throw new RequisicaoInvalidaException("O duelo tem 5 ou 10 questões.");
        LocalDateTime agora = agora();
        if (aberto(aluno, agora).isPresent()) {
            throw new ConflitoException("Você já tem um duelo aberto. Termine ou cancele antes de chamar outro amigo.");
        }
        if (aberto(amigo, agora).isPresent()) {
            throw new ConflitoException(perfis.primeiroNome(amigo) + " está em outro duelo agora. Tente daqui a pouco.");
        }
        List<UUID> questoes = sortear(aluno, amigo, tamanho, agora);
        var duelo = new Duelo(UUID.randomUUID(), aluno, amigo, tamanho, Situacao.CONVIDADO, agora, agora.plus(CONVITE),
                null, null);
        registro.criar(duelo, questoes);
        if (!registro.reservar(duelo.id(), List.of(aluno, amigo))) {
            throw new ConflitoException("Um de vocês acabou de entrar em outro duelo. Tente daqui a pouco.");
        }
        avisos.enviar(List.of(amigo), new Aviso(CategoriaAviso.DUELO_CONVITE,
                perfis.primeiroNome(aluno) + " chamou você para um duelo ao vivo",
                tamanho + " questões, " + PERGUNTA.toSeconds() + " segundos cada. O convite vale por "
                        + CONVITE.toMinutes() + " minutos.", "/client/duelo", "duelo:" + duelo.id()));
        return tela(duelo, aluno, agora);
    }

    /** O duelo aberto do aluno ou, sem ele, o último que terminou há pouco. */
    @Transactional
    public Optional<Tela> atual(ContaAutenticada conta) {
        UUID aluno = aluno(conta);
        LocalDateTime agora = agora();
        return aberto(aluno, agora).or(() -> registro.terminadoDesde(aluno, agora.minus(RECENTE)))
                .map(d -> tela(d, aluno, agora));
    }

    @Transactional
    public Tela aceitar(ContaAutenticada conta, UUID id) {
        UUID aluno = aluno(conta);
        LocalDateTime agora = agora();
        Duelo duelo = travar(id, aluno);
        if (!duelo.desafiado().equals(aluno)) throw new AcessoNegadoException("Só quem foi chamado aceita o duelo.");
        if (duelo.situacao() == Situacao.ACEITO) return tela(duelo, aluno, agora);
        exigirConvite(fechar(duelo, agora));
        registro.aceitar(id, agora.plus(CONTAGEM));
        return tela(travar(id, aluno), aluno, agora);
    }

    @Transactional
    public Tela recusar(ContaAutenticada conta, UUID id) {
        return desfazer(conta, id, false);
    }

    @Transactional
    public Tela cancelar(ContaAutenticada conta, UUID id) {
        return desfazer(conta, id, true);
    }

    /**
     * Resposta à questão {@code numero}, que precisa estar em pergunta. A resposta também segue pelo quiz.
     *
     * @param numero a partir de 1, para um envio atrasado não cair na questão seguinte
     */
    @Transactional
    public Tela responder(ContaAutenticada conta, UUID id, int numero, String alternativa) {
        UUID aluno = aluno(conta);
        LocalDateTime agora = agora();
        Duelo duelo = travar(id, aluno);
        if (duelo.situacao() != Situacao.ACEITO || duelo.fim() != null) {
            throw new ConflitoException("Este duelo não está em andamento.");
        }
        var respostas = registro.respostas(id);
        var linha = Linha.de(duelo, respostas);
        var momento = linha.em(agora);
        if (momento.fase() != Fase.PERGUNTA || momento.ordem() + 1 != numero) {
            throw new ConflitoException("O tempo desta questão acabou.");
        }
        if (respostas.stream().anyMatch(r -> r.aluno().equals(aluno) && r.ordem() == momento.ordem())) {
            throw new ConflitoException("Você já respondeu esta questão.");
        }
        UUID questao = registro.questoes(id).get(momento.ordem());
        var correcao = quiz.responder(questao, alternativa, conta);
        long ms = Math.max(0, Duration.between(linha.inicios().get(momento.ordem()), agora).toMillis());
        int pontos = correcao.acertou()
                ? (int) Math.max(PONTOS_MINIMOS, PONTOS_MAXIMOS - ms * PERDA_POR_SEGUNDO / 1000) : 0;
        if (!registro.responder(id, new Resposta(aluno, momento.ordem(), correcao.alternativa(), correcao.acertou(), pontos,
                agora))) {
            throw new ConflitoException("Você já respondeu esta questão.");
        }
        return tela(duelo, aluno, agora);
    }

    private Tela desfazer(ContaAutenticada conta, UUID id, boolean doDesafiante) {
        UUID aluno = aluno(conta);
        LocalDateTime agora = agora();
        Duelo duelo = travar(id, aluno);
        if (!(doDesafiante ? duelo.desafiante() : duelo.desafiado()).equals(aluno)) {
            throw new AcessoNegadoException(doDesafiante ? "Só quem chamou cancela o convite."
                    : "Só quem foi chamado recusa o duelo.");
        }
        exigirConvite(fechar(duelo, agora));
        registro.terminar(id, doDesafiante ? Situacao.CANCELADO : Situacao.RECUSADO, agora);
        return tela(travar(id, aluno), aluno, agora);
    }

    private static void exigirConvite(Duelo duelo) {
        if (duelo.situacao() != Situacao.CONVIDADO || duelo.fim() != null) {
            throw new ConflitoException(duelo.situacao() == Situacao.CONVIDADO ? "O convite expirou."
                    : "Este convite já foi respondido.");
        }
    }

    /** O duelo sem fim que ainda vale. Os vencidos ou terminados recebem o fim, para não aparecerem de novo. */
    private Optional<Duelo> aberto(UUID aluno, LocalDateTime agora) {
        for (Duelo d : registro.semFim(aluno)) {
            Duelo atualizado = fechar(d, agora);
            if (atualizado.fim() == null) return Optional.of(atualizado);
        }
        return Optional.empty();
    }

    /** Grava o fim do convite vencido ou do duelo cuja última questão já passou. */
    private Duelo fechar(Duelo d, LocalDateTime agora) {
        if (d.fim() != null) return d;
        LocalDateTime fim = null;
        if (d.situacao() == Situacao.CONVIDADO && !agora.isBefore(d.conviteAte())) fim = d.conviteAte();
        if (d.situacao() == Situacao.ACEITO) {
            LocalDateTime termino = Linha.de(d, registro.respostas(d.id())).fim();
            if (!agora.isBefore(termino)) fim = termino;
        }
        if (fim == null) return d;
        registro.terminar(d.id(), d.situacao(), fim);
        return new Duelo(d.id(), d.desafiante(), d.desafiado(), d.questoes(), d.situacao(), d.criadoEm(),
                d.conviteAte(), d.inicio(), fim);
    }

    private Tela tela(Duelo duelo, UUID aluno, LocalDateTime agora) {
        Duelo d = fechar(duelo, agora);
        UUID outro = d.oponente(aluno);
        var nomes = perfis.nomes(List.of(aluno, outro));
        var respostas = d.situacao() == Situacao.ACEITO ? registro.respostas(d.id()) : List.<Resposta>of();
        Fase fase;
        int ordem = -1;
        Long restante = null;
        if (d.situacao() == Situacao.RECUSADO) fase = Fase.RECUSADO;
        else if (d.situacao() == Situacao.CANCELADO) fase = Fase.CANCELADO;
        else if (d.situacao() == Situacao.CONVIDADO) {
            fase = d.fim() != null ? Fase.EXPIRADO : Fase.CONVITE;
            if (d.fim() == null) restante = Duration.between(agora, d.conviteAte()).toMillis();
        } else if (d.fim() != null) {
            fase = Fase.ENCERRADO;
        } else {
            var momento = Linha.de(d, respostas).em(agora);
            fase = momento.fase();
            ordem = momento.ordem();
            restante = Math.max(0, Duration.between(agora, momento.ate()).toMillis());
        }
        // Na pergunta, só contam as questões anteriores.
        int limite = fase == Fase.PERGUNTA || fase == Fase.CONTAGEM ? ordem : Integer.MAX_VALUE;
        Jogador voce = jogador(aluno, nomes.getOrDefault(aluno, "Você"), respostas, limite);
        Jogador oponente = jogador(outro, nomes.getOrDefault(outro, "Amigo"), respostas, limite);

        QuizCompartilhado.Questao questao = null;
        Character minha = null;
        Character gabarito = null;
        Boolean acertei = null;
        Boolean oponenteAcertou = null;
        boolean oponenteRespondeu = false;
        if (fase == Fase.PERGUNTA || fase == Fase.RESULTADO) {
            int atual = ordem;
            UUID id = registro.questoes(d.id()).get(atual);
            questao = quiz.questao(id, aluno).orElse(null);
            var minhaResposta = respostas.stream().filter(r -> r.aluno().equals(aluno) && r.ordem() == atual).findFirst();
            var dele = respostas.stream().filter(r -> r.aluno().equals(outro) && r.ordem() == atual).findFirst();
            minha = minhaResposta.map(Resposta::alternativa).orElse(null);
            oponenteRespondeu = dele.isPresent();
            if (fase == Fase.RESULTADO) {
                gabarito = quiz.gabarito(id, aluno).orElse(null);
                acertei = minhaResposta.map(Resposta::acertou).orElse(false);
                oponenteAcertou = dele.map(Resposta::acertou).orElse(false);
            }
        }
        Resultado resultado = fase != Fase.ENCERRADO ? null
                : voce.pontos() > oponente.pontos() ? Resultado.VITORIA
                : voce.pontos() < oponente.pontos() ? Resultado.DERROTA : Resultado.EMPATE;
        return new Tela(d.id(), fase, d.desafiante().equals(aluno), voce, oponente, d.questoes(), ordem + 1, restante,
                questao, minha, oponenteRespondeu, gabarito, acertei, oponenteAcertou, resultado, confronto(aluno, outro));
    }

    private Confronto confronto(UUID aluno, UUID outro) {
        int v = 0;
        int dr = 0;
        int e = 0;
        for (var c : registro.confrontos(aluno, outro)) {
            if (c.pontosDoPrimeiro() > c.pontosDoSegundo()) v++;
            else if (c.pontosDoPrimeiro() < c.pontosDoSegundo()) dr++;
            else e++;
        }
        return new Confronto(v, dr, e);
    }

    private static Jogador jogador(UUID id, String nome, List<Resposta> respostas, int antesDe) {
        int pontos = 0;
        int acertos = 0;
        for (var r : respostas) {
            if (!r.aluno().equals(id) || r.ordem() >= antesDe) continue;
            pontos += r.pontos();
            if (r.acertou()) acertos++;
        }
        return new Jogador(id, nome, pontos, acertos);
    }

    /** Questões abertas ao quiz para os dois, sem repetir. */
    private List<UUID> sortear(UUID aluno, UUID amigo, int tamanho, LocalDateTime agora) {
        Set<UUID> doAmigo = new HashSet<>(questoesDeProva.abertasAoQuiz(amigo, agora));
        List<UUID> comuns = new ArrayList<>(new LinkedHashSet<>(questoesDeProva.abertasAoQuiz(aluno, agora)));
        comuns.retainAll(doAmigo);
        if (comuns.size() < tamanho) {
            throw new RequisicaoInvalidaException("O banco ainda não tem questões suficientes para o duelo.");
        }
        Collections.shuffle(comuns, SORTEIO);
        return List.copyOf(comuns.subList(0, tamanho));
    }

    private Duelo travar(UUID id, UUID aluno) {
        return registro.travar(id).filter(d -> d.participa(aluno))
                .orElseThrow(() -> new NaoEncontradoException("Duelo não encontrado."));
    }

    private UUID aluno(ContaAutenticada conta) {
        return alunos.alunoDaConta(conta).orElseThrow(() -> new AcessoNegadoException("O duelo é para alunos."));
    }

    /** Em microssegundos, como o banco grava: o MySQL arredondaria os nanossegundos e a resposta ficaria no futuro. */
    private LocalDateTime agora() {
        return LocalDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    /**
     * Linha do tempo do duelo aceito. Cada pergunta começa {@link #RESULTADO} depois do fim da anterior e fecha no fim
     * do tempo ou na segunda resposta, o que vier antes.
     */
    record Linha(List<LocalDateTime> inicios, List<LocalDateTime> fechamentos, LocalDateTime fim) {
        record Momento(Fase fase, int ordem, LocalDateTime ate) {
        }

        static Linha de(Duelo d, List<Resposta> respostas) {
            List<LocalDateTime> inicios = new ArrayList<>();
            List<LocalDateTime> fechamentos = new ArrayList<>();
            LocalDateTime inicio = d.inicio();
            for (int i = 0; i < d.questoes(); i++) {
                int ordem = i;
                LocalDateTime limite = inicio.plus(PERGUNTA);
                var daQuestao = respostas.stream().filter(r -> r.ordem() == ordem).toList();
                boolean ambos = daQuestao.stream().anyMatch(r -> r.aluno().equals(d.desafiante()))
                        && daQuestao.stream().anyMatch(r -> r.aluno().equals(d.desafiado()));
                LocalDateTime fechamento = limite;
                if (ambos) {
                    LocalDateTime ultima = daQuestao.stream().map(Resposta::em).max(LocalDateTime::compareTo).orElseThrow();
                    if (ultima.isBefore(limite)) fechamento = ultima;
                }
                inicios.add(inicio);
                fechamentos.add(fechamento);
                inicio = fechamento.plus(RESULTADO);
            }
            return new Linha(inicios, fechamentos, inicio);
        }

        Momento em(LocalDateTime agora) {
            if (agora.isBefore(inicios.getFirst())) return new Momento(Fase.CONTAGEM, -1, inicios.getFirst());
            for (int i = 0; i < inicios.size(); i++) {
                LocalDateTime proximo = i + 1 < inicios.size() ? inicios.get(i + 1) : fim;
                if (agora.isBefore(fechamentos.get(i))) return new Momento(Fase.PERGUNTA, i, fechamentos.get(i));
                if (agora.isBefore(proximo)) return new Momento(Fase.RESULTADO, i, proximo);
            }
            return new Momento(Fase.ENCERRADO, inicios.size() - 1, fim);
        }
    }
}
