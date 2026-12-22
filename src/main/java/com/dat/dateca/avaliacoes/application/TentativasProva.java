package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.avaliacoes.contracts.ProvaRespondidaEvent;
import com.dat.dateca.domain.prova.*;
import com.dat.dateca.questoes.contracts.ComentariosEditoriais;
import com.dat.dateca.shared.storage.FileStoragePort;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Casos de uso da tentativa de prova: abrir, iniciar, salvar rascunho, enviar, consultar o resultado e enviar
 * automaticamente quando o tempo acaba. O aluno é o perfil de aluno do usuário; nulo quando ele não tem um.
 */
@Service
@RequiredArgsConstructor
public class TentativasProva {
    private static final String INDISPONIVEL = "Esta prova não está disponível para respostas no momento";

    private final RegistroTentativas registro;
    private final ConvocacoesDoAluno convocacoes;
    private final Amizades amizades;
    private final SegmentosDoBanco segmentos;
    private final ComentariosEditoriais comentarios;
    private final FileStoragePort storage;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    /**
     * Abre a prova. Sem perfil de aluno, mostra a prova sem tentativa. Numa prova sem duração, abrir já registra o
     * início da tentativa. Numa prova com duração, só devolve a capa: o tempo começa em {@link #iniciar}.
     */
    @Transactional(noRollbackFor = ProvaConflitoException.class) // o envio automático precisa ser gravado
    public ProvaAlunoDTO abrir(UUID id, UUID aluno) {
        if (aluno == null) {
            Prova prova = registro.prova(id).orElseThrow(() -> naoEncontrada(id));
            exigirVisivel(prova, null);
            exigirSegmentoLiberado(prova);
            exigirAtiva(prova, INDISPONIVEL);
            return new ProvaAlunoDTO(prova, storage);
        }
        Prova prova = registro.travarProva(id).orElseThrow(() -> naoEncontrada(id));
        exigirVisivel(prova, aluno);
        exigirParticipante(prova, aluno);
        exigirSemSubmissao(prova, aluno);
        ProvaTentativa tentativa = registro.tentativa(id, aluno).orElse(null);
        if (tentativa == null) exigirNovasTentativas(prova);
        if (tentativa == null && prova.getDuracaoMinutos() != null) {
            exigirAtiva(prova, INDISPONIVEL);
            return ProvaAlunoDTO.naoIniciada(prova);
        }
        return abrirTentativa(prova, tentativa, aluno);
    }

    /** Começa a contar o tempo. Idempotente: chamar de novo devolve a mesma tentativa, com o mesmo prazo. */
    @Transactional(noRollbackFor = ProvaConflitoException.class) // o envio automático precisa ser gravado
    public ProvaAlunoDTO iniciar(UUID id, UUID aluno) {
        if (aluno == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem iniciar provas");
        }
        Prova prova = registro.travarProva(id).orElseThrow(() -> naoEncontrada(id));
        exigirVisivel(prova, aluno);
        exigirParticipante(prova, aluno);
        exigirSemSubmissao(prova, aluno);
        return abrirTentativa(prova, registro.tentativa(id, aluno).orElse(null), aluno);
    }

    /** Salva as respostas marcadas até agora, para o envio automático quando o tempo acabar. */
    @Transactional
    public ProvaTentativaDTO salvarRascunho(UUID id, ProvaRascunhoForm form, UUID aluno) {
        if (aluno == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem responder provas");
        }
        Prova prova = registro.prova(id).orElseThrow(() -> naoEncontrada(id));
        ProvaTentativa tentativa = registro.tentativa(id, aluno)
                .orElseThrow(() -> new ProvaConflitoException("Inicie a prova antes de salvar respostas"));
        Instant agora = clock.instant();
        // Conferido antes de ler as respostas: depois do prazo, o aluno recebe o conflito, não a validação.
        if (tentativa.isFinalizada() || !tentativa.prazoResposta().aceitaRespostas(agora)) {
            throw new ProvaConflitoException("O tempo desta prova acabou");
        }
        tentativa.salvarRascunho(CorrecaoProva.ler(prova, form.respostas(), aluno), agora);
        return new ProvaTentativaDTO(tentativa, agora);
    }

    /**
     * Corrige e grava a prova. Depois do fim do tempo, com a tolerância, as respostas enviadas são ignoradas e
     * vale o rascunho salvo no servidor, como no envio automático. A trava da prova serializa envios
     * simultâneos do mesmo aluno: o segundo encontra a submissão e recebe conflito.
     */
    @Transactional
    public ProvaResultadoDTO responder(UUID id, ProvaResponderForm form, UUID aluno) {
        Prova prova = registro.travarProva(id).orElseThrow(() -> naoEncontrada(id));
        if (aluno == null) {
            throw new ProvaAccessDeniedException("Apenas alunos podem responder provas");
        }
        exigirVisivel(prova, aluno);
        exigirParticipante(prova, aluno);
        exigirSemSubmissao(prova, aluno);

        Instant agora = clock.instant();
        ProvaTentativa tentativa = registro.tentativa(id, aluno).orElse(null);
        if (tentativa == null) {
            if (prova.getDuracaoMinutos() != null) {
                throw new ProvaConflitoException("Inicie a prova antes de responder");
            }
            tentativa = novaTentativa(prova, aluno, agora);
        }
        if (tentativa.prazoResposta().expirado(agora)) {
            return finalizar(prova, tentativa, CorrecaoProva.validasDoRascunho(prova, tentativa), true, agora);
        }
        if (tentativa.getPrazo() == null) {
            exigirAtiva(prova, "Esta prova não está ativa para respostas no momento");
        }
        return finalizar(prova, tentativa, CorrecaoProva.ler(prova, form.respostas(), aluno), false, agora);
    }

    /**
     * Grava como entrega as respostas dadas na aula ao vivo, com as letras originais. Não exige a prova aberta: a aula
     * pode usar uma aplicação agendada, para os alunos não verem as questões antes. Só vale para quem está convocado
     * e ainda não entregou, e não lança exceção, para uma recusa não desfazer a gravação dos outros alunos.
     *
     * @return se a entrega foi gravada agora
     */
    @Transactional
    public boolean registrarAoVivo(UUID id, UUID aluno, Map<UUID, Character> originais) {
        Prova prova = registro.travarProva(id).orElse(null);
        if (prova == null || aluno == null || !convocacoes.provas(aluno).contains(id) || registro.respondeu(id, aluno)) {
            return false;
        }
        Instant agora = clock.instant();
        ProvaTentativa tentativa = registro.tentativa(id, aluno)
                .orElseGet(() -> registro.iniciar(new ProvaTentativa(prova, aluno, agora)));
        finalizar(prova, tentativa, CorrecaoProva.exibidas(prova, aluno, originais), false, agora);
        return true;
    }

    /** Resultado da prova já respondida pelo aluno. No modo prova, o gabarito só vem depois do encerramento. */
    @Transactional
    public ProvaResultadoDTO resultado(UUID id, UUID aluno) {
        if (aluno == null) {
            throw new ProvaAccessDeniedException("Apenas alunos têm resultado de prova");
        }
        Prova prova = registro.prova(id).orElseThrow(() -> naoEncontrada(id));
        ProvaTentativa tentativa = registro.tentativa(id, aluno).orElse(null);
        if (tentativa != null && !tentativa.isFinalizada()) {
            finalizarSeVencida(tentativa.getId());
        }
        ProvaSubmissao submissao = registro.submissao(id, aluno)
                .orElseThrow(() -> new ProvaNaoEncontradaException("Você ainda não respondeu esta prova"));
        boolean automatico = tentativa != null && tentativa.isEnvioAutomatico();
        return comComentarios(ProvaResultadoDTO.de(prova, submissao, automatico, clock));
    }

    /**
     * Envia com o rascunho uma tentativa cujo tempo acabou. Seguro com várias instâncias: a prova fica travada e a
     * existência da submissão é conferida depois da trava.
     *
     * @return se a tentativa foi enviada agora
     */
    @Transactional
    public boolean finalizarSeVencida(UUID tentativaId) {
        ProvaTentativa tentativa = registro.tentativa(tentativaId).orElse(null);
        if (tentativa == null || tentativa.isFinalizada()) {
            return false;
        }
        Prova prova = registro.travarProva(tentativa.getProvaId()).orElse(null);
        if (prova == null) {
            registro.descartar(tentativa);
            return false;
        }
        Instant agora = clock.instant();
        if (!tentativa.prazoResposta().expirado(agora) || registro.respondeu(prova.getId(), tentativa.getStudentId())) {
            return false;
        }
        finalizar(prova, tentativa, CorrecaoProva.validasDoRascunho(prova, tentativa), true, agora);
        return true;
    }

    private ProvaAlunoDTO abrirTentativa(Prova prova, ProvaTentativa tentativa, UUID aluno) {
        Instant agora = clock.instant();
        if (tentativa == null) {
            tentativa = novaTentativa(prova, aluno, agora);
        } else if (tentativa.prazoResposta().expirado(agora)) {
            finalizar(prova, tentativa, CorrecaoProva.validasDoRascunho(prova, tentativa), true, agora);
            throw new ProvaConflitoException("O tempo acabou. As respostas salvas foram enviadas.");
        } else if (tentativa.getPrazo() == null) {
            exigirAtiva(prova, INDISPONIVEL);
        }
        return new ProvaAlunoDTO(prova, storage, new ProvaTentativaDTO(tentativa, agora), aluno);
    }

    private ProvaTentativa novaTentativa(Prova prova, UUID aluno, Instant agora) {
        exigirNovasTentativas(prova);
        exigirAtiva(prova, INDISPONIVEL);
        if (prova.getMaxParticipantes() != null && registro.vagasOcupadas(prova.getId()) >= prova.getMaxParticipantes()) {
            throw new ProvaConflitoException("O limite de participantes desta prova foi atingido");
        }
        return registro.iniciar(new ProvaTentativa(prova, aluno, agora));
    }

    private ProvaResultadoDTO finalizar(Prova prova, ProvaTentativa tentativa, Map<UUID, Character> respostas,
                                        boolean automatico, Instant agora) {
        tentativa.finalizar(agora, automatico);
        var nota = CorrecaoProva.corrigir(prova, tentativa.getStudentId(), respostas);
        ProvaSubmissao submissao = registro.registrar(new ProvaSubmissao(prova, tentativa.getStudentId(),
                nota.respostas(), nota.pontuacao(), nota.acertos()));
        eventos.publishEvent(new ProvaRespondidaEvent(submissao.getId(), prova.getId(), tentativa.getStudentId()));
        return comComentarios(ProvaResultadoDTO.de(prova, submissao, automatico, clock));
    }

    /**
     * Quem cria a prova de aluno escolheu as questões: não entra no ranking dela. No desafio rápido as questões são
     * sorteadas, e o autor responde como os outros.
     */
    private static void exigirParticipante(Prova prova, UUID aluno) {
        if (prova.isDeAluno() && !prova.isSorteada() && prova.getCriadorId().equals(aluno)) {
            throw new ProvaConflitoException("Você criou esta prova. Ela é respondida pelos participantes.");
        }
    }

    private void exigirVisivel(Prova prova, UUID aluno) {
        prova.exigirVisivelPara(aluno, () -> convocacoes.provas(aluno).contains(prova.getId()),
                () -> amizades.amigos(prova.getCriadorId(), aluno));
    }

    /** Quem já começou conclui a prova mesmo que ela seja substituída ou mude para um segmento em rascunho. */
    private void exigirNovasTentativas(Prova prova) {
        exigirSegmentoLiberado(prova);
        if (prova.getProximaVersaoId() != null) {
            throw new ProvaConflitoException("Esta versão foi substituída. Abra a versão atual em Provas disponíveis.");
        }
    }

    private void exigirSegmentoLiberado(Prova prova) {
        if (prova.ocultaPeloSegmento(segmentos.liberados())) throw naoEncontrada(prova.getId());
    }

    private void exigirAtiva(Prova prova, String mensagem) {
        if (!"Ativo".equals(prova.getStatusCalculado(clock))) {
            throw new ProvaConflitoException(mensagem);
        }
    }

    private void exigirSemSubmissao(Prova prova, UUID aluno) {
        if (registro.respondeu(prova.getId(), aluno)) {
            throw new ProvaConflitoException("Você já respondeu esta prova");
        }
    }

    private static ProvaNaoEncontradaException naoEncontrada(UUID id) {
        return new ProvaNaoEncontradaException("Prova não encontrada: " + id);
    }

    private ProvaResultadoDTO comComentarios(ProvaResultadoDTO resultado) {
        if (!resultado.gabaritoDisponivel()) return resultado;
        var textos = comentarios.comentarios(resultado.gabarito().stream().map(i -> i.provaQuestaoId().toString()).toList());
        if (textos.isEmpty()) return resultado;
        var itens = resultado.gabarito().stream().map(i -> {
            String texto = textos.get(i.provaQuestaoId().toString());
            if (texto == null) return i;
            if (i.comment() != null && !i.comment().isBlank()) texto = i.comment() + "\n\n" + texto;
            return new ProvaResultadoItemDTO(i.provaQuestaoId(), i.correctAnswer(), i.respostaEscolhida(), i.correta(), texto);
        }).toList();
        return new ProvaResultadoDTO(resultado.pontuacao(), resultado.totalQuestoes(), resultado.acertos(), itens,
                true, resultado.gabaritoLiberadoEm(), resultado.envioAutomatico());
    }
}
