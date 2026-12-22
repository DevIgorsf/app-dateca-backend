package com.dat.dateca.domain.simulado;

import java.time.LocalDateTime;
import com.dat.dateca.avaliacoes.contracts.HistoricoDeRespostas;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.avaliacoes.contracts.SimuladoFinalizadoEvent;

import com.dat.dateca.domain.prova.PrazoResposta;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaQuestao;
import com.dat.dateca.domain.prova.ProvaQuestaoAlunoDTO;
import com.dat.dateca.domain.prova.ProvaQuestaoRepository;
import com.dat.dateca.domain.prova.ProvaRascunhoForm;
import com.dat.dateca.domain.prova.ProvaRespostaForm;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.HashSet;
import java.util.Comparator;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** Simulados de treino com o banco oficial inteiro, menos as questões das provas que o aluno ainda vai fazer. */
@Service
@RequiredArgsConstructor
public class SimuladoService {

    static final int LIMITE_HISTORICO = 50;

    private final SimuladoRepository simulados;
    private final ProvaQuestaoRepository provaQuestoes;
    private final BancoDeTreino banco;
    private final HistoricoDeRespostas historico;
    private final SegmentosDoBanco segmentos;
    private final FileStoragePort storage;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final Classificacoes classificacoes;

    @Transactional(readOnly = true)
    public SimuladoOpcoesDTO opcoes(UUID current, FiltroSimulado filtro) {
        return Simulados.opcoes(candidatas(exigirAluno(current)), filtro);
    }

    static final int TAMANHO_PAGINA_BANCO = 20;

    /** Banco liberado ao aluno para montar uma prova: o mesmo do simulado, com o enunciado e sem o gabarito. */
    @Transactional(readOnly = true)
    public BancoParaProvaDTO bancoParaProva(UUID current, FiltroSimulado filtro, String texto, int pagina) {
        var todas = candidatas(exigirAluno(current));
        var vistas = new HashSet<UUID>();
        List<Simulados.Candidata> encontradas = Simulados.filtrar(todas, filtro).stream()
                .filter(q -> vistas.add(q.chave()))
                .sorted(Comparator.comparing(Simulados.Candidata::ano, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(q -> q.banca() == null ? "" : q.banca())
                        .thenComparing(Simulados.Candidata::id))
                .toList();
        String busca = texto == null ? "" : texto.strip();
        if (!busca.isEmpty() && !encontradas.isEmpty()) {
            String padrao = "%" + busca.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            Set<UUID> comTexto = provaQuestoes.comTexto(encontradas.stream().map(Simulados.Candidata::id).toList(), padrao);
            encontradas = encontradas.stream().filter(q -> comTexto.contains(q.id())).toList();
        }
        int inicio = Math.min(Math.max(pagina, 0) * TAMANHO_PAGINA_BANCO, encontradas.size());
        var trecho = encontradas.subList(inicio, Math.min(inicio + TAMANHO_PAGINA_BANCO, encontradas.size()));
        Map<UUID, ProvaQuestao> textos = provaQuestoes.findAllById(trecho.stream().map(Simulados.Candidata::id).toList())
                .stream().collect(Collectors.toMap(ProvaQuestao::getId, q -> q));
        var itens = trecho.stream().filter(q -> textos.containsKey(q.id())).map(q -> {
            var questao = textos.get(q.id());
            var alternativas = new ArrayList<String>();
            for (char letra = 'A'; letra <= 'E'; letra++) {
                alternativas.add(questao.possuiAlternativa(letra) ? questao.alternativa(letra) : null);
            }
            return new BancoParaProvaDTO.Item(q.id(), questao.getStatement(), alternativas, q.banca(), q.ano(),
                    q.disciplina(), q.especialidade(), q.assunto());
        }).toList();
        return new BancoParaProvaDTO(encontradas.size(), Math.max(pagina, 0), TAMANHO_PAGINA_BANCO, itens,
                Simulados.opcoes(todas, filtro));
    }

    @Transactional
    public SimuladoDTO criar(SimuladoForm form, UUID current) {
        UUID aluno = exigirAluno(current);
        FiltroSimulado filtro = form.filtro();
        List<UUID> sorteadas = Simulados.sortear(Simulados.filtrar(candidatas(aluno), filtro), form.quantidade(),
                ThreadLocalRandom.current());
        if (sorteadas.isEmpty()) {
            throw new SimuladoConflitoException("Não há questões com esses filtros. Retire algum filtro e tente de novo.");
        }
        return paraDTO(simulados.save(new Simulado(aluno, filtro, form.duracaoMinutos(), sorteadas, clock.instant())));
    }

    @Transactional(readOnly = true)
    public List<SimuladoResumoDTO> listar(UUID current) {
        return simulados.findByStudentIdOrderByCriadoEmDesc(exigirAluno(current), PageRequest.of(0, LIMITE_HISTORICO))
                .stream().map(SimuladoResumoDTO::new).toList();
    }

    /** Se o tempo já acabou, envia o rascunho antes de devolver. */
    @Transactional
    public SimuladoDTO buscar(UUID id, UUID current) {
        Simulado simulado = doAluno(id, current);
        if (!simulado.isFinalizado() && simulado.prazoResposta().expirado(clock.instant())) {
            finalizarSeVencido(id);
        }
        return paraDTO(simulado);
    }

    @Transactional
    public SimuladoRascunhoDTO salvarRascunho(UUID id, ProvaRascunhoForm form, UUID current) {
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
    public SimuladoDTO finalizar(UUID id, ProvaRascunhoForm form, UUID current) {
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
    public SimuladoDTO refazer(UUID id, UUID current) {
        Simulado original = doAluno(id, current);
        Set<UUID> existentes = questoesPorId(original).keySet();
        List<UUID> questoes = original.getQuestoes().stream()
                .map(q -> q.getProvaQuestaoId())
                .filter(existentes::contains)
                .toList();
        if (questoes.isEmpty()) {
            throw new SimuladoConflitoException("As questões deste simulado não estão mais disponíveis");
        }
        return paraDTO(simulados.save(original.refazer(questoes, clock.instant())));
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
        Set<UUID> retidas = retidas(simulado, questoes.keySet());
        List<SimuladoDTO.Questao> itens = new ArrayList<>();
        for (var item : simulado.getQuestoes()) {
            ProvaQuestao questao = questoes.get(item.getProvaQuestaoId());
            if (questao == null) {
                continue; // prova editada ou excluída depois do sorteio
            }
            boolean retida = retidas.contains(questao.getId());
            boolean corrigida = finalizado && !retida;
            itens.add(new SimuladoDTO.Questao(
                    ProvaQuestaoAlunoDTO.de(questao, storage),
                    questao.getProva().getTitulo(),
                    dados.get(questao.getId()).topico(),
                    item.getRespostaEscolhida(),
                    corrigida ? questao.getCorrectAnswer() : null,
                    corrigida ? item.getAcertou() : null,
                    corrigida ? questao.getComment() : null,
                    retida));
        }
        return new SimuladoDTO(simulado.getId(), simulado.filtros(), simulado.getDuracaoMinutos(), simulado.getCriadoEm(), simulado.getPrazo(), clock.instant(),
                PrazoResposta.TOLERANCIA.toSeconds(), simulado.getRascunhoSalvoEm(), finalizado,
                simulado.getFinalizadoEm(), simulado.isEnvioAutomatico(), simulado.getAcertos(),
                finalizado ? simulado.getTotalQuestoes() : itens.size(), itens);
    }

    private Map<UUID, ProvaQuestao> questoesPorId(Simulado simulado) {
        List<UUID> ids = simulado.getQuestoes().stream().map(q -> q.getProvaQuestaoId()).toList();
        return provaQuestoes.findAllById(ids).stream().collect(Collectors.toMap(ProvaQuestao::getId, q -> q));
    }

    // ponytail: classifica o banco em memória a cada consulta. Levar os filtros ao SQL se passar de dezenas de milhares.
    private List<Simulados.Candidata> candidatas(UUID aluno) {
        Set<UUID> protegidas = banco.protegidas(aluno, LocalDateTime.now(clock));
        var questoes = banco.questoes(segmentos.liberados()).stream()
                .filter(q -> !protegidas.contains(q.chave())).toList();
        var fichas = classificacoes.atuais(questoes.stream().map(BancoDeTreino.Questao::id).toList());
        var respostas = historico.respostas(aluno);
        var chaves = banco.chaves(respostas.stream().map(HistoricoDeRespostas.Resposta::questao).distinct().toList());
        Map<UUID, Boolean> ultimas = new HashMap<>();
        // A resposta de uma questão que não existe mais fica na chave nula, que ninguém consulta.
        respostas.forEach(r -> ultimas.put(chaves.get(r.questao()), r.acertou()));
        return questoes.stream().map(q -> {
            var ficha = fichas.get(q.id());
            return new Simulados.Candidata(q.id(), q.chave(), ficha.disciplina(), ficha.especialidade(), ficha.assunto(),
                    FiltroSimulado.limpar(q.banca()), q.ano(), ultimas.get(q.chave()));
        }).toList();
    }

    /** Questões do simulado corrigido cujo gabarito precisa esperar a entrega de uma prova. */
    private Set<UUID> retidas(Simulado simulado, Set<UUID> questoes) {
        if (!simulado.isFinalizado()) return Set.of();
        Set<UUID> protegidas = banco.protegidas(simulado.getStudentId(), LocalDateTime.now(clock));
        if (protegidas.isEmpty()) return Set.of();
        return banco.chaves(questoes).entrySet().stream().filter(e -> protegidas.contains(e.getValue()))
                .map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private Simulado doAluno(UUID id, UUID current) {
        return simulados.findByIdAndStudentId(id, exigirAluno(current))
                .orElseThrow(() -> new EntityNotFoundException("Simulado não encontrado: " + id));
    }

    private static UUID exigirAluno(UUID current) {
        if (current == null) {
            throw new ProvaAccessDeniedException("Apenas alunos fazem simulados");
        }
        return current;
    }
}
