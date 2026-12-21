package com.dat.dateca.domain.desempenho;

import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.avaliacoes.contracts.ProvasPublicadas;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Consulta única de desempenho por tópico. O aluno e a turma (professor/admin) usam o mesmo
 * {@link #evolucao(FiltroDesempenho, int)}; só o filtro muda.
 */
@Service
@RequiredArgsConstructor
public class DesempenhoConsultaService {

    static final int SEMANAS_PADRAO = 12;
    static final int SEMANAS_MAXIMO = 52;
    /** Preenche listas de filtro desligado: "in ()" é inválido no MySQL. */
    private static final Set<UUID> SEM_FILTRO = Set.of(new UUID(0, 0));

    private final DesempenhoQuestaoRepository repository;
    private final ProvasPublicadas provasPublicadas;
    private final Clock clock;

    @Transactional(readOnly = true)
    public EvolucaoDTO evolucaoDoAluno(UUID aluno, Integer semanas) {
        return evolucaoDoAluno(aluno, semanas, false);
    }

    @Transactional(readOnly=true)
    public EvolucaoDTO evolucaoDoAluno(UUID aluno, Integer semanas, boolean atual) {
        if (aluno == null) {
            throw new AcessoNegadoException("Apenas alunos têm evolução própria");
        }
        return evolucao(FiltroDesempenho.doAluno(aluno), semanas(semanas), atual);
    }

    /** Administradores veem todas as provas; professores, só as que importaram. */
    @Transactional(readOnly = true)
    public EvolucaoDTO evolucaoDaTurma(ContaAutenticada usuario, Integer semanas, UUID provaId, String disciplina) {
        return evolucaoDaTurma(usuario, semanas, provaId, disciplina, false);
    }

    @Transactional(readOnly=true)
    public EvolucaoDTO evolucaoDaTurma(ContaAutenticada usuario, Integer semanas, UUID provaId, String disciplina, boolean atual) {
        Collection<UUID> provas = provasPermitidas(usuario);
        if (provaId != null) {
            if (provas != null && !provas.contains(provaId)) {
                throw new AcessoNegadoException("Você não tem permissão para acessar esta prova");
            }
            provas = Set.of(provaId);
        }
        return evolucao(FiltroDesempenho.daTurma(provas, disciplina), semanas(semanas), atual);
    }

    /** Provas que o usuário pode usar como filtro na visão da turma. */
    @Transactional(readOnly = true)
    public List<ProvaFiltroDTO> provasDaTurma(ContaAutenticada usuario) {
        var publicadas = usuario.papel() == Papel.ADMIN
                ? provasPublicadas.todas() : provasPublicadas.importadasPor(usuario.contaId());
        return publicadas.stream().map(p -> new ProvaFiltroDTO(p.id(), p.titulo(), p.disciplina())).toList();
    }

    EvolucaoDTO evolucao(FiltroDesempenho filtro, int semanas) {
        return evolucao(filtro, semanas, false);
    }

    @Transactional(readOnly=true)
    EvolucaoDTO evolucao(FiltroDesempenho filtro, int semanas, boolean atual) {
        LocalDate semanaFinal = EvolucaoCalculator.inicioDaSemana(LocalDate.now(clock));
        LocalDate semanaInicial = semanaFinal.minusWeeks(semanas - 1L);
        if (filtro.vazio()) {
            return EvolucaoCalculator.calcular(List.of(), Map.of(), semanaInicial, semanas);
        }

        LocalDate ate = semanaFinal.plusDays(6);
        boolean todosAlunos = filtro.alunos() == null;
        boolean todasProvas = filtro.provas() == null;
        Collection<UUID> alunos = todosAlunos ? SEM_FILTRO : filtro.alunos();
        Collection<UUID> provas = todasProvas ? SEM_FILTRO : filtro.provas();

        LocalDate hoje = LocalDate.now(clock);
        List<ContagemTopicoDia> contagens = (atual ? repository.contarPorTopicoEDiaAtual(semanaInicial, ate, filtro.fontes(),
                todosAlunos, alunos, todasProvas, provas, filtro.disciplina(), filtro.ocultarModoProvaAberto(), hoje) : repository.contarPorTopicoEDia(semanaInicial, ate, filtro.fontes(),
                todosAlunos, alunos, todasProvas, provas, filtro.disciplina(), filtro.ocultarModoProvaAberto(), hoje));
        Map<String, Long> alunosPorTopico = (atual ? repository.contarAlunosPorTopicoAtual(semanaInicial, ate, filtro.fontes(),
                        todosAlunos, alunos, todasProvas, provas, filtro.disciplina(),
                        filtro.ocultarModoProvaAberto(), hoje) : repository.contarAlunosPorTopico(semanaInicial, ate, filtro.fontes(),
                        todosAlunos, alunos, todasProvas, provas, filtro.disciplina(),
                        filtro.ocultarModoProvaAberto(), hoje)).stream()
                .collect(Collectors.toMap(ContagemAlunosTopico::topico, ContagemAlunosTopico::alunos));

        return EvolucaoCalculator.calcular(contagens, alunosPorTopico, semanaInicial, semanas);
    }

    /** {@code null} quando o usuário pode ver todas as provas. */
    private Collection<UUID> provasPermitidas(ContaAutenticada usuario) {
        return switch (usuario.papel()) {
            case ADMIN -> null;
            case PROFESSOR -> provasPublicadas.idsImportadasPor(usuario.contaId());
            default -> throw new AcessoNegadoException("Você não tem permissão para acessar esta prova");
        };
    }

    private static int semanas(Integer pedidas) {
        if (pedidas == null) {
            return SEMANAS_PADRAO;
        }
        if (pedidas < 1 || pedidas > SEMANAS_MAXIMO) {
            throw new RequisicaoInvalidaException("Escolha entre 1 e " + SEMANAS_MAXIMO + " semanas");
        }
        return pedidas;
    }
}
