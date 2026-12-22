package com.dat.dateca.academico.infrastructure;

import com.dat.dateca.academico.contracts.CadastroDeProfessores;
import com.dat.dateca.domain.professor.Professor;
import com.dat.dateca.domain.professor.ProfessorCreate;
import com.dat.dateca.domain.professor.ProfessorRepository;
import com.dat.dateca.identidade.contracts.CadastroDeContas;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class CadastroDeProfessoresJpa implements CadastroDeProfessores {
    private final ProfessorRepository professores;
    private final CadastroDeContas contas;

    @Override
    public long cadastrar(long matricula, String nome, String telefone, String email, String senha) {
        String login = Long.toString(matricula);
        if (contas.loginEmUso(login)) throw new MatriculaEmUso();
        var professor = professores.save(new Professor(new ProfessorCreate(matricula, nome, telefone, email)));
        long conta = contas.criarProfessor(login, senha);
        professor.vincular(conta);
        return conta;
    }
}
