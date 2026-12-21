package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.MovimentoDaTurma;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.academico.contracts.TurmaDocente;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.domain.prova.MontagemProvaService;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Provas aplicadas a uma turma. Acadêmico confere o dono da turma e a mantém bloqueada até o fim da transação;
 * assim, matrícula e publicação simultâneas não divergem.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class AplicacaoTurma {
    private final Turmas turmas;
    private final AlunosDaConta alunos;
    private final PerfisDeAlunos perfis;
    private final RegistroAplicacoes registro;
    private final MontagemProvaService montagem;
    private final Convocacoes convocacoes;
    private final Clock clock;

    public record Participante(UUID id, String nome, String situacao, LocalDateTime inclusao, long responsavel) {
    }

    public record Aplicacao(UUID id, String titulo, int versao, LocalDate abertura, LocalDate encerramento,
                            Integer minutos, boolean gabaritoAoFinal, String status, List<Participante> participantes,
                            int elegiveis, int entregas, int ausentes, Double adesao) {
    }

    public record Detalhe(TurmaDocente turma, List<AlunoDaTurma> alunos, List<MovimentoDaTurma> historico,
                          List<Aplicacao> aplicacoes) {
    }

    public record Publicacao(@NotNull @Valid MontagemProvaService.Pedido prova,
                             @NotEmpty List<@NotNull UUID> destinatarios) {
    }

    public record Recebida(UUID provaId, String turma, String titulo, String situacao, String status,
                           LocalDate abertura, LocalDate encerramento, Integer minutos, boolean gabaritoAoFinal) {
    }

    public record Painel(List<TurmaDocente> turmas, List<Recebida> provas) {
    }

    public Detalhe detalhe(ContaAutenticada conta, UUID id) {
        var turma = turmas.reservar(conta, id);
        return new Detalhe(turma, turmas.matriculados(id), turmas.movimentos(id),
                registro.daTurma(id).stream().map(this::relatorio).toList());
    }

    public MontagemProvaService.Publicada publicar(ContaAutenticada conta, UUID id, Publicacao pedido) {
        turmas.reservarAtiva(conta, id);
        var atuais = turmas.matriculados(id).stream().map(AlunoDaTurma::id).toList();
        if (atuais.isEmpty() || atuais.size() != pedido.destinatarios().size()
                || !new HashSet<>(atuais).equals(new HashSet<>(pedido.destinatarios()))) {
            throw new ProvaConflitoException("A lista da turma mudou. Atualize a prévia antes de publicar.");
        }
        var prova = montagem.montarParaTurma(pedido.prova(), conta);
        registro.aplicar(prova.getId(), id);
        for (var aluno : atuais) convocacoes.incluir(prova, aluno, conta.contaId());
        return new MontagemProvaService.Publicada(prova.getId(), prova.getTitulo(), prova.getQuestoes().size());
    }

    /** Convoca um aluno que entrou depois ou dispensa um convocado que ainda não começou. */
    public void ajustar(ContaAutenticada conta, UUID turma, UUID id, UUID aluno, boolean dispensar) {
        turmas.reservarAtiva(conta, turma);
        if (!registro.aplicada(id, turma)) throw new ProvaAccessDeniedException();
        var prova = registro.travarProva(id).orElseThrow(ProvaAccessDeniedException::new);
        if ("Encerrado".equals(prova.getStatusCalculado(clock))) throw new ProvaConflitoException("Avaliação encerrada.");
        if (dispensar) {
            if (!registro.dispensar(id, aluno, conta.contaId()))
                throw new ProvaConflitoException("Só é possível dispensar antes do início da tentativa.");
            return;
        }
        if (turmas.matriculados(turma).stream().noneMatch(a -> a.id().equals(aluno)))
            throw new ProvaInvalidaException("Aluno fora da turma.");
        if (registro.convocado(id, aluno)) throw new ProvaConflitoException("Aluno já convocado.");
        convocacoes.incluir(prova, aluno, conta.contaId());
    }

    private Aplicacao relatorio(UUID id) {
        var prova = registro.prova(id).orElseThrow();
        Map<UUID, RegistroAplicacoes.Convocado> convocados = registro.convocados(id, LocalDate.now(clock)).stream()
                .collect(Collectors.toMap(RegistroAplicacoes.Convocado::aluno, Function.identity()));
        List<Participante> linhas = new ArrayList<>();
        int total = 0, entregas = 0, ausentes = 0;
        for (var perfil : perfis.perfis(convocados.keySet())) {
            var c = convocados.get(perfil.id());
            linhas.add(new Participante(perfil.id(), perfil.nome(), c.situacao(), c.inclusao(), c.responsavel()));
            switch (c.situacao()) {
                case "DISPENSADO" -> { continue; }
                case "AUTOMATICO", "ENTREGUE" -> entregas++;
                case "AUSENTE" -> ausentes++;
            }
            total++;
        }
        return new Aplicacao(id, prova.getTitulo(), prova.getVersao(), prova.getDataAbertura(),
                prova.getDataEncerramento(), prova.getDuracaoMinutos(), prova.isGabaritoAoFinal(),
                prova.getStatusCalculado(clock), linhas, total, entregas, ausentes,
                total == 0 ? null : Math.round(entregas * 1000.0 / total) / 10.0);
    }

    @Transactional(readOnly = true)
    public Painel painel(ContaAutenticada conta) {
        if (conta.papel() != Papel.STUDENT) throw new ProvaAccessDeniedException();
        var aluno = alunos.alunoDaConta(conta)
                .orElseThrow(() -> new ProvaAccessDeniedException("Perfil de aluno não vinculado."));
        var hoje = LocalDate.now(clock);
        var recebidas = registro.doAluno(aluno, hoje);
        var nomes = turmas.nomes(recebidas.stream().map(RegistroAplicacoes.ProvaDoAluno::turma).distinct().toList());
        return new Painel(turmas.doAluno(aluno), recebidas.stream().map(p -> new Recebida(p.prova(),
                nomes.get(p.turma()), p.titulo(), p.situacao(), status(p, hoje), p.abertura(), p.encerramento(),
                p.minutos(), p.gabaritoAoFinal())).toList());
    }

    private static String status(RegistroAplicacoes.ProvaDoAluno p, LocalDate hoje) {
        if (p.encerramento() != null && p.encerramento().isBefore(hoje)) return "Encerrado";
        return p.abertura() != null && p.abertura().isAfter(hoje) ? "Agendado" : "Ativo";
    }
}
