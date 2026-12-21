package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.ConvocacoesDoAluno;
import com.dat.dateca.domain.turma.Convocacoes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class ConvocacoesDoAlunoTurmas implements ConvocacoesDoAluno {
    private final Convocacoes convocacoes;

    @Override
    public Set<UUID> provas(UUID aluno) {
        return convocacoes.provas(aluno);
    }
}
