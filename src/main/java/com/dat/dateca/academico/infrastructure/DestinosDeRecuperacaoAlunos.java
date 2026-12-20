package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.identidade.contracts.DestinosDeRecuperacao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
class DestinosDeRecuperacaoAlunos implements DestinosDeRecuperacao {
    private final StudentRepository alunos;

    @Override
    public Optional<String> emailDoAluno(String login) {
        return Optional.ofNullable(alunos.findByUserLogin(login)).map(aluno -> aluno.getEmail())
                .filter(email -> !email.isBlank());
    }
}
