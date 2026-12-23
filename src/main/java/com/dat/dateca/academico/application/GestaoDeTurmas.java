package com.dat.dateca.academico.application;

import com.dat.dateca.academico.contracts.AlunoDaTurma;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.InstituicoesDasTurmas;
import com.dat.dateca.academico.contracts.PerfilAcademico;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.academico.contracts.VinculosAcademicos;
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

/**
 * Turmas do docente e matrículas dos alunos. As avaliações aplicadas à turma ficam em Avaliações.
 *
 * <p>A turma da instituição (M6, I4) é criada por um professor com vaga e contrato vigente. Só aceita alunos com vaga
 * na mesma instituição e contrato vigente, e só o docente que ainda participa dela a administra. O gestor da
 * instituição acompanha as turmas dela sem alterá-las.
 */

@Service
@Transactional
@RequiredArgsConstructor
public class GestaoDeTurmas implements Turmas {
    private static final String SEM_ACESSO = "Você não tem permissão para acessar esta prova";

    private final RegistroTurmas registro;
    private final AlunosDaConta alunos;
    private final InstituicoesDasTurmas instituicoes;
    private final VinculosAcademicos vinculos;
    private final PerfisDeAlunos perfis;
    private final EnvioAvisos avisos;
    private final Clock clock;

    public record Cadastro(@NotBlank @Size(max = 120) String nome, @NotBlank @Size(max = 120) String disciplina,
                           @NotBlank @Size(max = 60) String periodo, Boolean daInstituicao) {
        public Cadastro(String nome, String disciplina, String periodo) {
            this(nome, disciplina, periodo, null);
        }
    }

    /** A instituição em que o professor pode criar turmas agora, ou nula. */
    public record Opcoes(InstituicaoDaTurma instituicao) {
    }

    public record InstituicaoDaTurma(long id, String nome) {
    }

    /** Linha do relatório do gestor. */
    public record TurmaDaInstituicao(TurmaDocente turma, String professor, int alunos) {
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
        var achada = registro.travarDoDocente(turma, conta.contaId())
                .orElseThrow(() -> new AcessoNegadoException("Turma indisponível."));
        if (achada.instituicao() == null) return achada;
        // Quem saiu da instituição deixa de administrar as turmas dela.
        var vinculo = instituicoes.vaga(conta.contaId()).filter(v -> v.instituicao() == achada.instituicao())
                .orElseThrow(() -> new AcessoNegadoException("Turma indisponível."));
        return achada.comInstituicao(vinculo.nome());
    }

    /** Turma da instituição gerida pela conta, só para leitura. */
    private TurmaDocente daGestao(ContaAutenticada conta, UUID turma) {
        var gestao = instituicoes.gestao(conta.contaId())
                .orElseThrow(() -> new AcessoNegadoException("Turma indisponível."));
        return registro.travarPorId(turma).filter(t -> t.instituicao() != null && t.instituicao() == gestao.instituicao())
                .map(t -> t.semConvite().comInstituicao(gestao.nome()))
                .orElseThrow(() -> new AcessoNegadoException("Turma indisponível."));
    }

    private TurmaDocente ativa(ContaAutenticada conta, UUID id) {
        var turma = propria(conta, id);
        if (!turma.ativa()) throw new ConflitoException("Turma arquivada.");
        return turma;
    }

    /** Turmas do docente. As da instituição de que ele saiu ficam de fora. */
    public List<TurmaDocente> listar(ContaAutenticada conta) {
        exigirDocente(conta);
        var vinculo = instituicoes.vaga(conta.contaId());
        return registro.doDocente(conta.contaId()).stream()
                .filter(t -> t.instituicao() == null || vinculo.filter(v -> v.instituicao() == t.instituicao()).isPresent())
                .map(t -> t.instituicao() == null ? t : t.comInstituicao(vinculo.get().nome())).toList();
    }

    public Opcoes opcoes(ContaAutenticada conta) {
        exigirDocente(conta);
        return new Opcoes(instituicoes.vaga(conta.contaId()).filter(InstituicoesDasTurmas.Vinculo::vigente)
                .map(v -> new InstituicaoDaTurma(v.instituicao(), v.nome())).orElse(null));
    }

    public TurmaDocente criar(ContaAutenticada conta, Cadastro dados) {
        exigirDocente(conta);
        Long instituicao = null;
        if (Boolean.TRUE.equals(dados.daInstituicao())) {
            instituicao = instituicoes.vaga(conta.contaId()).filter(InstituicoesDasTurmas.Vinculo::vigente)
                    .map(InstituicoesDasTurmas.Vinculo::instituicao)
                    .orElseThrow(() -> new ConflitoException("Para criar uma turma da instituição, você precisa de uma vaga de professor com contrato vigente."));
        }
        var id = UUID.randomUUID();
        registro.criar(id, conta.contaId(), dados.nome().strip(), dados.disciplina().strip(), dados.periodo().strip(), instituicao);
        return propria(conta, id);
    }

    /** Relatório do gestor: as turmas da instituição, com o professor e os alunos matriculados. */
    @Transactional(readOnly = true)
    public List<TurmaDaInstituicao> daInstituicao(ContaAutenticada conta) {
        if (conta.papel() != Papel.GESTOR) throw new AcessoNegadoException("Acesso restrito à gestão da instituição.");
        var gestao = instituicoes.gestao(conta.contaId())
                .orElseThrow(() -> new AcessoNegadoException("Sua conta não gerencia nenhuma instituição."));
        var nomes = new java.util.HashMap<Long, String>();
        return registro.daInstituicao(gestao.instituicao()).stream().map(d -> new TurmaDaInstituicao(
                d.turma().semConvite().comInstituicao(gestao.nome()),
                nomes.computeIfAbsent(d.docente(), c -> vinculos.nome(c, PerfilAcademico.PROFESSOR).orElse("Professor #" + c)),
                d.alunos())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DaInstituicao> turmasDaInstituicao(long instituicao) {
        var nomeDaInstituicao = instituicoes.nomes(List.of(instituicao)).get(instituicao);
        var nomes = new java.util.HashMap<Long, String>();
        return registro.daInstituicao(instituicao).stream().map(d -> new DaInstituicao(
                d.turma().semConvite().comInstituicao(nomeDaInstituicao),
                nomes.computeIfAbsent(d.docente(), c -> vinculos.nome(c, PerfilAcademico.PROFESSOR).orElse("Professor #" + c))))
                .toList();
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
        if (turma.instituicao() != null) {
            var vinculo = instituicoes.vaga(conta.contaId());
            if (vinculo.filter(v -> v.instituicao() == turma.instituicao() && v.vigente()).isEmpty()) {
                String nome = instituicoes.nomes(List.of(turma.instituicao())).getOrDefault(turma.instituicao(), "uma instituição");
                throw new ConflitoException("Esta turma é de " + nome + " e só aceita alunos com vaga nela e contrato vigente.");
            }
        }
        if (matricular(conta, turma.id(), aluno, true)) avisarEntrada(turma, aluno);
    }

    /** Uma vez por aluno e turma: quem sai e volta não gera outro aviso. */
    private void avisarEntrada(TurmaDocente turma, UUID aluno) {
        registro.docente(turma.id()).ifPresent(docente -> avisos.enviarAsContas(List.of(docente), new Aviso(
                CategoriaAviso.ALUNO_ENTROU_NA_TURMA, "Aluno novo na turma",
                perfis.primeiroNome(aluno) + " entrou na turma " + turma.nome() + " pelo convite.", "/admin/turmas",
                "TURMA:" + turma.id() + ":ENTROU:" + aluno)));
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

    /** @return se a matrícula mudou */
    private boolean matricular(ContaAutenticada conta, UUID turma, UUID aluno, boolean entrada) {
        var atual = registro.travarMatricula(turma, aluno);
        if (atual.isEmpty() && !entrada) throw new RequisicaoInvalidaException("Matrícula inexistente.");
        if (atual.isPresent() && atual.get() == entrada) return false;
        registro.matricular(turma, aluno, conta.contaId(), entrada);
        return true;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TurmaDocente reservar(ContaAutenticada conta, UUID turma) {
        return conta.papel() == Papel.GESTOR ? daGestao(conta, turma) : propria(conta, turma);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public TurmaDocente reservarAtiva(ContaAutenticada conta, UUID turma) {
        return ativa(conta, turma);
    }

    @Override
    public void encerrarMatriculasNaInstituicao(long instituicao, long contaAluno, long autor) {
        for (var m : registro.matriculasNaInstituicao(instituicao, contaAluno)) registro.matricular(m.turma(), m.aluno(), autor, false);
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
        return comNomes(registro.doAluno(aluno));
    }

    @Override
    public Map<UUID, String> nomes(Collection<UUID> turmas) {
        return turmas.isEmpty() ? Map.of() : registro.nomes(turmas);
    }

    private List<TurmaDocente> comNomes(List<TurmaDocente> lista) {
        var ids = lista.stream().map(TurmaDocente::instituicao).filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return lista;
        var nomes = instituicoes.nomes(ids);
        return lista.stream().map(t -> t.instituicao() == null ? t : t.comInstituicao(nomes.get(t.instituicao()))).toList();
    }
}
