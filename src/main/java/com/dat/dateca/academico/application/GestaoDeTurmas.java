package com.dat.dateca.academico.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.MovimentoDaTurma;
import com.dat.dateca.academico.contracts.TurmaDocente;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Turmas do docente e matrículas dos alunos. As avaliações aplicadas à turma ficam em Avaliações. */
@Service
@Transactional
@RequiredArgsConstructor
public class GestaoDeTurmas implements Turmas {
    private static final String SEM_ACESSO = "Você não tem permissão para acessar esta prova";

    private final RegistroTurmas registro;
    private final AlunosDaConta alunos;
    private final Clock clock;

    public record Cadastro(@NotBlank @Size(max = 120) String nome, @NotBlank @Size(max = 120) String disciplina,
                           @NotBlank @Size(max = 60) String periodo) {
    }

    private UUID aluno(ContaAutenticada conta) {
        if (conta.papel() != Papel.STUDENT) throw new AcessoNegadoException(SEM_ACESSO);
        return alunos.alunoDaConta(conta)
                .orElseThrow(() -> new AcessoNegadoException("Perfil de aluno não vinculado."));
    }

    private static void exigirDocente(ContaAutenticada conta) {
        if (conta.papel() != Papel.PROFESSOR && conta.papel() != Papel.ADMIN)
            throw new AcessoNegadoException("Acesso restrito ao painel docente.");
    }

    private TurmaDocente propria(ContaAutenticada conta, UUID turma) {
        exigirDocente(conta);
        return registro.travarDoDocente(turma, conta.contaId())
                .orElseThrow(() -> new AcessoNegadoException("Turma indisponível."));
    }

    private TurmaDocente ativa(ContaAutenticada conta, UUID id) {
        var turma = propria(conta, id);
        if (!turma.ativa()) throw new ConflitoException("Turma arquivada.");
        return turma;
    }

    public List<TurmaDocente> listar(ContaAutenticada conta) {
        exigirDocente(conta);
        return registro.doDocente(conta.contaId());
    }

    public TurmaDocente criar(ContaAutenticada conta, Cadastro dados) {
        exigirDocente(conta);
        var id = UUID.randomUUID();
        registro.criar(id, conta.contaId(), dados.nome().strip(), dados.disciplina().strip(), dados.periodo().strip());
        return propria(conta, id);
    }

    public void arquivar(ContaAutenticada conta, UUID id, boolean arquivada) {
        propria(conta, id);
        registro.arquivar(id, arquivada);
    }

    /** Gera um convite novo com a validade informada, ou revoga o atual se ela for nula. */
    public void convite(ContaAutenticada conta, UUID id, LocalDate fim) {
        ativa(conta, id);
        if (fim != null && fim.isBefore(LocalDate.now(clock)))
            throw new RequisicaoInvalidaException("Validade já encerrada.");
        registro.convidar(id, fim == null ? null : UUID.randomUUID(), fim);
    }

    public void entrar(ContaAutenticada conta, UUID codigo) {
        var aluno = aluno(conta);
        var turma = registro.travarPeloConvite(codigo, LocalDate.now(clock))
                .orElseThrow(() -> new RequisicaoInvalidaException("Convite inválido, revogado ou expirado."));
        matricular(conta, turma.id(), aluno, true);
    }

    public void remover(ContaAutenticada conta, UUID turma, UUID aluno) {
        ativa(conta, turma);
        matricular(conta, turma, aluno, false);
    }

    public void sair(ContaAutenticada conta, UUID turma) {
        var aluno = aluno(conta);
        registro.travar(turma);
        matricular(conta, turma, aluno, false);
    }

    private void matricular(ContaAutenticada conta, UUID turma, UUID aluno, boolean entrada) {
        var atual = registro.travarMatricula(turma, aluno);
        if (atual.isEmpty() && !entrada) throw new RequisicaoInvalidaException("Matrícula inexistente.");
        if (atual.isPresent() && atual.get() == entrada) return;
        registro.matricular(turma, aluno, conta.contaId(), entrada);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TurmaDocente reservar(ContaAutenticada conta, UUID turma) {
        return propria(conta, turma);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TurmaDocente reservarAtiva(ContaAutenticada conta, UUID turma) {
        return ativa(conta, turma);
    }

    @Override
    public List<AlunoDaTurma> matriculados(UUID turma) {
        return registro.matriculados(turma);
    }

    @Override
    public List<MovimentoDaTurma> movimentos(UUID turma) {
        return registro.movimentos(turma);
    }

    @Override
    public List<TurmaDocente> doAluno(UUID aluno) {
        return registro.doAluno(aluno);
    }

    @Override
    public Map<UUID, String> nomes(Collection<UUID> turmas) {
        return turmas.isEmpty() ? Map.of() : registro.nomes(turmas);
    }
}
