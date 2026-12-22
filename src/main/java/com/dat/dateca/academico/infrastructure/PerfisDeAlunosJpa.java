package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.PerfilAluno;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.academico.contracts.PontuacaoDeAlunos;
import com.dat.dateca.domain.student.Student;
import com.dat.dateca.domain.student.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PerfisDeAlunosJpa implements PerfisDeAlunos, PontuacaoDeAlunos {
    private final StudentRepository alunos;

    private static PerfilAluno converter(Student s) {
        return new PerfilAluno(s.getId(), s.getRegistrationNumber(), s.getName(), s.getPoints(), s.isRankingOculto());
    }

    @Override
    public Optional<PerfilAluno> perfil(UUID aluno) {
        return alunos.findById(aluno).map(PerfisDeAlunosJpa::converter);
    }

    @Override
    public Optional<UUID> alunoVinculado(long conta) {
        return Optional.ofNullable(alunos.findByUsuarioId(conta)).map(Student::getId);
    }

    @Override
    public List<PerfilAluno> perfis(Collection<UUID> ids) {
        if (ids.isEmpty()) return List.of();
        return alunos.findByIdInOrderByNameAscIdAsc(ids).stream().map(PerfisDeAlunosJpa::converter).toList();
    }

    @Override
    public Pagina buscar(String texto, int pagina, int tamanho, List<Ordem> ordem) {
        var sort = Sort.by(ordem.stream()
                .map(o -> new Sort.Order(o.crescente() ? Sort.Direction.ASC : Sort.Direction.DESC, o.campo())).toList());
        var resultado = alunos.search(texto, PageRequest.of(pagina, tamanho, sort));
        return new Pagina(resultado.map(PerfisDeAlunosJpa::converter).getContent(), resultado.getTotalElements());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void creditar(UUID aluno, int pontos) {
        alunos.findById(aluno).orElseThrow().addPontuacao(pontos);
    }

    @Override
    public Pagina ranking(Collection<UUID> ids, int pagina, int tamanho) {
        var resultado = alunos.findRankingByIds(ids, PageRequest.of(pagina, tamanho));
        return new Pagina(resultado.map(PerfisDeAlunosJpa::converter).getContent(), resultado.getTotalElements());
    }

    @Override
    public int posicao(PerfilAluno aluno, Collection<UUID> ids) {
        return (int) alunos.countHigherRankedAmong(ids, aluno.pontos(), aluno.matricula()) + 1;
    }
}
