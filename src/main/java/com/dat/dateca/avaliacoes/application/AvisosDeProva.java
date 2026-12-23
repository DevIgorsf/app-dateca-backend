package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.VisibilidadeProva;
import com.dat.dateca.shared.tempo.Fuso;
import com.dat.dateca.social.contracts.Amizades;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Decide quem recebe cada aviso de prova e com que texto. A entrega e a deduplicação ficam em Avisos. */
@Service
@RequiredArgsConstructor
public class AvisosDeProva {

    /** Só avisa sobre provas que abriram há pouco, para não avisar de provas antigas no primeiro deploy. */
    static final Duration JANELA_ABERTURA = Duration.ofHours(1);

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EnvioAvisos avisos;
    private final RegistroAvisos registro;
    private final RegistroAplicacoes aplicacoes;
    private final Amizades amizades;
    private final SegmentosDoBanco segmentos;
    private final PerfisDeAlunos alunos;
    private final Clock clock;

    /** Prova aberta agora: "nova prova"; agendada: "abre em". Encerrada não gera aviso. */
    @Transactional
    public int avisarPublicacao(UUID provaId) {
        Optional<Prova> encontrada = registro.prova(provaId).filter(Prova::isPublicada)
                .filter(p -> !p.ocultaPeloSegmento(segmentos.liberados()));
        if (encontrada.isEmpty()) {
            return 0;
        }
        Prova prova = encontrada.get();
        return switch (prova.getStatusCalculado(clock)) {
            case "Ativo" -> enviarAoPublico(prova, aberta(prova, CategoriaAviso.PROVA_PUBLICADA, "Nova prova disponível"));
            case "Agendado" -> enviarAoPublico(prova, new Aviso(CategoriaAviso.PROVA_AGENDADA,
                    "Prova agendada", prova.getTitulo() + " abre " + quandoAbre(prova) + ".",
                    linkResponder(prova), "AGENDADA:" + prova.getId()));
            default -> 0;
        };
    }

    /** Provas que abriram dentro da janela e ainda não foram avisadas. */
    @Transactional(readOnly = true)
    public List<UUID> provasRecemAbertas() {
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.now(clock);
        return registro.publicadasComAbertura(hoje.minusDays(1), hoje).stream()
                .filter(p -> p.getProximaVersaoId() == null)
                .filter(p -> {
                    Instant abertura = abertura(p);
                    return !abertura.isAfter(agora) && abertura.isAfter(agora.minus(JANELA_ABERTURA));
                })
                .filter(p -> "Ativo".equals(p.getStatusCalculado(clock)))
                .map(Prova::getId)
                .toList();
    }

    /**
     * Avisa a abertura de uma prova agendada. Só a instância que reivindica a abertura envia.
     *
     * @return quantas notificações foram gravadas; 0 se outra instância já tinha avisado
     */
    @Transactional
    public int avisarAbertura(UUID provaId) {
        if (!registro.reivindicarAbertura(provaId, clock.instant())) {
            return 0;
        }
        return registro.prova(provaId)
                .map(prova -> enviarAoPublico(prova, aberta(prova, CategoriaAviso.PROVA_INICIADA, "Prova aberta")))
                .orElse(0);
    }

    /**
     * Avisa os amigos que fizeram menos pontos na prova. No modo prova, enquanto o ranking não é liberado, ninguém é
     * avisado: o aviso revelaria a pontuação antes da hora.
     */
    @Transactional
    public int avisarSuperacaoNaProva(UUID provaId, UUID alunoId) {
        Prova prova = registro.prova(provaId).orElse(null);
        if (prova == null || !prova.isRankingDisponivel()) {
            return 0;
        }
        List<ProvaSubmissao> todas = registro.entregasPorAcertos(provaId);
        ProvaSubmissao minha = todas.stream().filter(s -> s.getStudentId().equals(alunoId)).findFirst().orElse(null);
        if (minha == null || !alunos.ocultosNoRanking(List.of(alunoId)).isEmpty()) {
            return 0;
        }
        Set<UUID> amigos = Set.copyOf(amizades.amigosDe(alunoId));
        List<UUID> superados = todas.stream()
                .filter(s -> amigos.contains(s.getStudentId()) && s.getPontuacao() < minha.getPontuacao())
                .map(ProvaSubmissao::getStudentId)
                .distinct()
                .toList();
        if (superados.isEmpty()) {
            return 0;
        }
        String nome = alunos.primeiroNome(alunoId);
        return avisos.enviar(superados, new Aviso(CategoriaAviso.AMIGO_SUPEROU_PROVA,
                nome + " passou você",
                nome + " fez " + minha.getPontuacao() + " pts em " + prova.getTitulo() + ".",
                "/client/provas/responder/" + provaId,
                "SUPEROU:" + alunoId + ":PROVA:" + provaId));
    }

    /** Avisa o professor das turmas que receberam a prova: um aviso por prova e por dia, não um por resposta. */
    @Transactional
    public int avisarRespostasNaAplicacao(UUID provaId) {
        Prova prova = registro.prova(provaId).orElse(null);
        if (prova == null || prova.getVisibilidade() != VisibilidadeProva.TURMA) {
            return 0;
        }
        List<Long> docentes = aplicacoes.docentes(provaId);
        if (docentes.isEmpty()) {
            return 0;
        }
        return avisos.enviarAsContas(docentes, new Aviso(CategoriaAviso.RESPOSTAS_NA_APLICACAO,
                "Respostas na prova da turma", prova.getTitulo() + " recebeu respostas hoje. Veja o relatório na turma.",
                "/admin/turmas", "RESPOSTAS:" + provaId + ":" + LocalDate.now(clock)));
    }

    /**
     * TODOS: todos os alunos menos o autor. AMIGOS e provas de alunos, mesmo os desafios públicos: só os amigos do
     * autor, para que um aluno não envie avisos a toda a plataforma.
     */
    private int enviarAoPublico(Prova prova, Aviso n) {
        if (prova.getVisibilidade() == VisibilidadeProva.TURMA) {
            return avisos.enviar(aplicacoes.destinatarios(prova.getId()), n);
        }
        if (prova.getVisibilidade() == VisibilidadeProva.AMIGOS || prova.isDeAluno()) {
            return avisos.enviar(amizades.amigosDe(prova.getCriadorId()), n);
        }
        return avisos.enviarATodos(prova.getCriadorId(), n);
    }

    /** Publicada já aberta e aberta pelo job usam a mesma chave: quem já foi avisado não recebe de novo. */
    private Aviso aberta(Prova prova, CategoriaAviso tipo, String titulo) {
        return new Aviso(tipo, titulo, prova.getTitulo() + " já pode ser respondida.",
                linkResponder(prova), "ABERTA:" + prova.getId());
    }

    private String quandoAbre(Prova prova) {
        String texto = "em " + prova.getDataAbertura().format(DIA);
        return prova.getHoraAbertura() == null ? texto : texto + " às " + prova.getHoraAbertura().format(HORA);
    }

    private static Instant abertura(Prova prova) {
        LocalTime hora = prova.getHoraAbertura() == null ? LocalTime.MIDNIGHT : prova.getHoraAbertura();
        return prova.getDataAbertura().atTime(hora).atZone(Fuso.ALUNOS).toInstant();
    }

    private static String linkResponder(Prova prova) {
        return "/client/provas/responder/" + prova.getId();
    }
}
