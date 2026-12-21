package com.dat.dateca.domain.simulado;

import com.dat.dateca.domain.friendship.FriendshipRepository;
import com.dat.dateca.domain.friendship.FriendshipStatus;
import com.dat.dateca.domain.prova.PrazoResposta;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.questoes.contracts.Classificacoes;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Simulados de treino. As questões vêm de provas publicadas que o aluno pode ver e cujo gabarito ele já pode
 * conhecer: provas encerradas, ou provas que ele já respondeu fora do modo prova.
 */
@Service
@RequiredArgsConstructor
public class SimuladoService {

    static final int LIMITE_HISTORICO = 50;

    /** Marcador para o {@code in} da consulta quando o aluno não tem amigos: lista vazia não é aceita em todo banco. */
    private static final Set<UUID> SEM_AMIGOS = Set.of(new UUID(0, 0));

    private final SimuladoRepository simulados;
    private final ProvaQuestaoRepository provaQuestoes;
    private final FriendshipRepository amizades;
    private final FileStoragePort storage;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final Classificacoes classificacoes;

    @Transactional(readOnly = true)
    public SimuladoOpcoesDTO opcoes(Student current, String disciplina) {
        List<ProvaQuestao> pool = pool(exigirAluno(current));
        var dados=classificacoes.atuais(pool.stream().map(ProvaQuestao::getId).toList());
        List<ProvaQuestao> daDisciplina = pool.stream()
                .filter(q -> disciplina==null || disciplina.equals(dados.get(q.getId()).disciplina())).toList();
        return new SimuladoOpcoesDTO(
                Simulados.agruparPorOrigem(daDisciplina).size(),
                contarPor(pool, q -> dados.get(q.getId()).disciplina()),
                contarPor(daDisciplina, q -> dados.get(q.getId()).topico()));
    }

    @Transactional
    public SimuladoDTO criar(SimuladoForm form, Student current) {
        UUID aluno = exigirAluno(current);
        String disciplina = vazioComoNulo(form.disciplina());
        String topico = vazioComoNulo(form.topico());

        var liberadas=pool(aluno);
        var dados=classificacoes.atuais(liberadas.stream().map(ProvaQuestao::getId).toList());
        List<ProvaQuestao> pool = liberadas.stream().filter(q -> {
            var ficha=dados.get(q.getId());
            return (disciplina==null || disciplina.equals(ficha.disciplina()))
                    && (topico==null || topico.equals(ficha.topico()));
        }).toList();
        List<UUID> sorteadas = Simulados.sortear(pool, form.quantidade(), ThreadLocalRandom.current());
        if (sorteadas.isEmpty()) {
            throw new SimuladoConflitoException(
                    "Ainda não há questões liberadas para simulado com esses filtros. As questões de uma prova entram "
                            + "depois que ela encerra ou depois que você a responde.");
        }

        Simulado simulado = simulados.save(new Simulado(aluno, disciplina, topico, form.duracaoMinutos(), sorteadas,
                null, clock.instant()));
        return paraDTO(simulado);
    }

    @Transactional(readOnly = true)
    public List<SimuladoResumoDTO> listar(Student current) {
        return simulados.findByStudentIdOrderByCriadoEmDesc(exigirAluno(current), PageRequest.of(0, LIMITE_HISTORICO))
                .stream().map(SimuladoResumoDTO::new).toList();
    }

    /** Se o tempo já acabou, envia o rascunho antes de devolver. */
    @Transactional
    public SimuladoDTO buscar(UUID id, Student current) {
        Simulado simulado = doAluno(id, current);
        if (!simulado.isFinalizado() && simulado.prazoResposta().expirado(clock.instant())) {
            finalizarSeVencido(id);
        }
        return paraDTO(simulado);
    }

    @Transactional
    public SimuladoRascunhoDTO salvarRascunho(UUID id, ProvaRascunhoForm form, Student current) {
        doAluno(id, current);
        Simulado simulado = simulados.travar(id).orElseThrow();
        Instant agora = clock.instant();
        if (simulado.isFinalizado() || simulado.prazoResposta().expirado(agora)) {
            throw new SimuladoConflitoException("O tempo deste simulado acabou");
        }
        simulado.salvarRascunho(lerRespostas(simulado, form.respostas()), agora);
        return new SimuladoRascunhoDTO(agora, simulado.getPrazo(), agora);
    }

    /**
     * Corrige o simulado. Depois do fim do tempo (com a tolerância), as respostas enviadas são ignoradas e vale o
     * rascunho salvo no servidor.
     */
    @Transactional
    public SimuladoDTO finalizar(UUID id, ProvaRascunhoForm form, Student current) {
        doAluno(id, current);
        Simulado simulado = simulados.travar(id).orElseThrow();
        if (simulado.isFinalizado()) {
            throw new SimuladoConflitoException("Este simulado já foi finalizado");
        }
        Instant agora = clock.instant();
        boolean automatico = simulado.prazoResposta().expirado(agora);
        if (!automatico) {
            simulado.salvarRascunho(lerRespostas(simulado, form.respostas()), agora);
        }
        corrigir(simulado, agora, automatico);
        return paraDTO(simulado);
    }

    /** Novo simulado com as mesmas questões (as que ainda existem) e a mesma duração. */
    @Transactional
    public SimuladoDTO refazer(UUID id, Student current) {
        Simulado original = doAluno(id, current);
        Set<UUID> existentes = questoesPorId(original).keySet();
        List<UUID> questoes = original.getQuestoes().stream()
                .map(q -> q.getProvaQuestaoId())
                .filter(existentes::contains)
                .toList();
        if (questoes.isEmpty()) {
            throw new SimuladoConflitoException("As questões deste simulado não estão mais disponíveis");
        }
        Simulado novo = simulados.save(new Simulado(original.getStudentId(), original.getDisciplina(),
                original.getTopico(), original.getDuracaoMinutos(), questoes, original.getId(), clock.instant()));
        return paraDTO(novo);
    }

    /**
     * Envia com o rascunho um simulado cujo tempo acabou. A trava na linha do simulado impede envio duplo entre
     * instâncias.
     *
     * @return se o simulado foi enviado agora
     */
    @Transactional
    public boolean finalizarSeVencido(UUID id) {
        Simulado simulado = simulados.travar(id).orElse(null);
        Instant agora = clock.instant();
        if (simulado == null || simulado.isFinalizado() || !simulado.prazoResposta().expirado(agora)) {
            return false;
        }
        corrigir(simulado, agora, true);
        return true;
    }

    private void corrigir(Simulado simulado, Instant agora, boolean automatico) {
        Map<UUID, ProvaQuestao> questoes = questoesPorId(simulado);
        Map<UUID, Character> corretas = new HashMap<>();
        questoes.forEach((id, q) -> corretas.put(id, q.getCorrectAnswer()));
        simulado.finalizar(corretas, agora, automatico);

        Map<UUID, Character> respostas = new HashMap<>();
        simulado.getQuestoes().stream()
                .filter(q -> questoes.containsKey(q.getProvaQuestaoId()))
                .forEach(q -> respostas.put(q.getProvaQuestaoId(), q.getRespostaEscolhida()));
        eventos.publishEvent(new SimuladoFinalizadoEvent(simulado.getId(), simulado.getStudentId(), respostas, agora));
    }

    private Map<UUID, Character> lerRespostas(Simulado simulado, List<ProvaRespostaForm> respostas) {
        Map<UUID, ProvaQuestao> questoes = questoesPorId(simulado);
        Map<UUID, Character> lidas = new HashMap<>();
        for (ProvaRespostaForm resposta : respostas) {
            if (lidas.put(resposta.provaQuestaoId(), resposta.respostaEscolhida()) != null) {
                throw new SimuladoInvalidoException("Questão repetida nas respostas");
            }
            ProvaQuestao questao = questoes.get(resposta.provaQuestaoId());
            if (questao == null) {
                throw new SimuladoInvalidoException("Questão fora deste simulado: " + resposta.provaQuestaoId());
            }
            if (!questao.possuiAlternativa(resposta.respostaEscolhida())) {
                throw new SimuladoInvalidoException("Selecione uma alternativa válida para cada questão");
            }
        }
        return lidas;
    }

    private SimuladoDTO paraDTO(Simulado simulado) {
        Map<UUID, ProvaQuestao> questoes = questoesPorId(simulado);
        var dados=classificacoes.atuais(questoes.keySet());
        boolean finalizado = simulado.isFinalizado();
        List<SimuladoDTO.Questao> itens = new ArrayList<>();
        for (var item : simulado.getQuestoes()) {
            ProvaQuestao questao = questoes.get(item.getProvaQuestaoId());
            if (questao == null) {
                continue; // prova editada ou excluída depois do sorteio
            }
            itens.add(new SimuladoDTO.Questao(
                    ProvaQuestaoAlunoDTO.de(questao, storage),
                    questao.getProva().getTitulo(),
                    dados.get(questao.getId()).topico(),
                    item.getRespostaEscolhida(),
                    finalizado ? questao.getCorrectAnswer() : null,
                    finalizado ? item.getAcertou() : null,
                    finalizado ? questao.getComment() : null));
        }
        return new SimuladoDTO(simulado.getId(), simulado.getDisciplina(), simulado.getTopico(),
                simulado.getDuracaoMinutos(), simulado.getCriadoEm(), simulado.getPrazo(), clock.instant(),
                PrazoResposta.TOLERANCIA.toSeconds(), simulado.getRascunhoSalvoEm(), finalizado,
                simulado.getFinalizadoEm(), simulado.isEnvioAutomatico(), simulado.getAcertos(),
                finalizado ? simulado.getTotalQuestoes() : itens.size(), itens);
    }

    private Map<UUID, ProvaQuestao> questoesPorId(Simulado simulado) {
        List<UUID> ids = simulado.getQuestoes().stream().map(q -> q.getProvaQuestaoId()).toList();
        return provaQuestoes.findAllById(ids).stream().collect(Collectors.toMap(ProvaQuestao::getId, q -> q));
    }

    private List<ProvaQuestao> pool(UUID aluno) {
        List<UUID> amigos = amizades.findFriendIds(aluno, FriendshipStatus.ACCEPTED);
        return provaQuestoes.poolParaSimulado(aluno, amigos.isEmpty() ? SEM_AMIGOS : amigos, LocalDate.now(clock));
    }

    private Simulado doAluno(UUID id, Student current) {
        return simulados.findByIdAndStudentId(id, exigirAluno(current))
                .orElseThrow(() -> new EntityNotFoundException("Simulado não encontrado: " + id));
    }

    private static UUID exigirAluno(Student current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos fazem simulados");
        }
        return current.getId();
    }

    private static List<SimuladoOpcoesDTO.Opcao> contarPor(List<ProvaQuestao> questoes,
                                                           Function<ProvaQuestao, String> chave) {
        Map<String, List<ProvaQuestao>> porNome = new TreeMap<>();
        questoes.forEach(q -> porNome.computeIfAbsent(Objects.requireNonNullElse(chave.apply(q), "Sem disciplina"), k -> new ArrayList<>()).add(q));
        return porNome.entrySet().stream()
                .map(e -> new SimuladoOpcoesDTO.Opcao(e.getKey(), Simulados.agruparPorOrigem(e.getValue()).size()))
                .sorted(Comparator.comparing(SimuladoOpcoesDTO.Opcao::questoes).reversed()
                        .thenComparing(SimuladoOpcoesDTO.Opcao::nome))
                .toList();
    }

    private static String vazioComoNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
