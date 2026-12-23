package com.dat.dateca.avisos.application;

import com.dat.dateca.avisos.contracts.DestinatarioDaConta;
import com.dat.dateca.avisos.domain.Destinatario;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Caixa de avisos de quem fez a requisição. O aluno lê a do perfil acadêmico; as outras contas, a própria. */
@Service
@RequiredArgsConstructor
public class Destinatarios {
    private final DestinatarioDaConta alunos;

    public Destinatario da(ContaAutenticada conta) {
        if (conta == null) throw new AcessoNegadoException("Entre na sua conta para ver os avisos.");
        if (conta.papel() == Papel.STUDENT) return aluno(conta);
        return new Destinatario.Conta(conta.contaId());
    }

    /** @throws AcessoNegadoException se a conta não for de aluno com perfil acadêmico */
    public Destinatario.Aluno aluno(ContaAutenticada conta) {
        if (conta == null || conta.papel() != Papel.STUDENT)
            throw new AcessoNegadoException("Apenas alunos recebem avisos no celular.");
        return alunos.destinatario(conta).map(Destinatario.Aluno::new)
                .orElseThrow(() -> new AcessoNegadoException("Conta sem perfil de aluno."));
    }
}
