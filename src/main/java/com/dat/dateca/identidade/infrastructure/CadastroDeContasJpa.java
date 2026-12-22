package com.dat.dateca.identidade.infrastructure;

import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.domain.user.UserRepository;
import com.dat.dateca.identidade.application.EnvioDeLinks;
import com.dat.dateca.identidade.contracts.CadastroDeContas;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class CadastroDeContasJpa implements CadastroDeContas {
    private final UserRepository contas;
    private final PasswordEncoder encoder;
    private final EnvioDeLinks links;

    @Override
    public long criarAluno(String login, String senha) {
        return contas.save(new User(null, login, encoder.encode(senha), RoleEnum.STUDENT)).getId();
    }

    @Override
    public long convidarProfessor(String login, String email) {
        var conta = new User(null, login, encoder.encode(UUID.randomUUID().toString()), RoleEnum.PROFESSOR);
        conta.setConvitePendente(true);
        contas.save(conta);
        links.enviarLink(conta, email, true);
        return conta.getId();
    }

    @Override
    public long criarProfessor(String login, String senha) {
        return contas.save(new User(null, login, encoder.encode(senha), RoleEnum.PROFESSOR)).getId();
    }

    @Override
    public long criarGestor(String login, String senha) {
        return contas.save(new User(null, login, encoder.encode(senha), RoleEnum.GESTOR)).getId();
    }

    @Override
    public boolean loginEmUso(String login) {
        return contas.existsByLogin(login);
    }

    @Override
    public void invalidarConvitePendente(long contaId) {
        var conta = contas.findById(contaId).orElseThrow();
        if (conta.isConvitePendente()) conta.revogar();
    }

    @Override
    public void trocarSenha(long contaId, String senha) {
        contas.findById(contaId).orElseThrow().setPassword(encoder.encode(senha));
    }
}
