package com.dat.dateca.domain.desempenho;

import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaRepository;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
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
    private final ProvaRepository provaRepository;
    private final com.dat.dateca.avaliacoes.contracts.ProvasPublicadas provasPublicadas;
    private final Clock clock;

    @Transactional(readOnly = true)
    public EvolucaoDTO evolucaoDoAluno(Student aluno, Integer semanas) {
        return evolucaoDoAluno(aluno, semanas, false);
    }

    @Transactional(readOnly=true)
    public EvolucaoDTO evolucaoDoAluno(Student aluno, Integer semanas, boolean atual) {
        if (aluno == null) {
            throw new ProvaAccessDeniedException("Apenas alunos têm evolução própria");
        }
        return evolucao(FiltroDesempenho.doAluno(aluno.getId()), semanas(semanas), atual);
    }

    /** Administradores veem todas as provas; professores, só as que importaram. */
    @Transactional(readOnly = true)
    public EvolucaoDTO evolucaoDaTurma(User usuario, Integer semanas, UUID provaId, String disciplina) {
        return evolucaoDaTurma(usuario, semanas, provaId, disciplina, false);
    }

    @Transactional(readOnly=true)
    public EvolucaoDTO evolucaoDaTurma(User usuario, Integer semanas, UUID provaId, String disciplina, boolean atual) {
        Collection<UUID> provas = provasPermitidas(usuario);
        if (provaId != null) {
            if (provas != null && !provas.contains(provaId)) {
                throw new ProvaAccessDeniedException();
            }
            provas = Set.of(provaId);
        }
        return evolucao(FiltroDesempenho.daTurma(provas, disciplina), semanas(semanas), atual);
    }

    /** Provas que o usuário pode usar como filtro na visão da turma. */
    @Transactional(readOnly = true)
    public List<ProvaFiltroDTO> provasDaTurma(User usuario) {
        var publicadas = usuario.getRoles() == RoleEnum.ADMIN
                ? provasPublicadas.todas() : provasPublicadas.importadasPor(usuario.getId());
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
    private Collection<UUID> provasPermitidas(User usuario) {
        return switch (usuario.getRoles()) {
            case ADMIN -> null;
            case PROFESSOR -> provaRepository.idsImportadasPor(usuario.getId());
            default -> throw new ProvaAccessDeniedException();
        };
    }

    private static int semanas(Integer pedidas) {
        if (pedidas == null) {
            return SEMANAS_PADRAO;
        }
        if (pedidas < 1 || pedidas > SEMANAS_MAXIMO) {
            throw new ProvaInvalidaException("Escolha entre 1 e " + SEMANAS_MAXIMO + " semanas");
        }
        return pedidas;
    }
}
