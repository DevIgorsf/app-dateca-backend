package com.dat.dateca.instituicoes.api;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao.Aberto;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao.Cadastro;
import com.dat.dateca.instituicoes.application.PessoasDaInstituicao.Minha;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Convites vistos por quem foi convidado. Abrir e cadastrar pelo link são públicos e exigem o token do e-mail;
 * as demais rotas usam a conta autenticada, de aluno, professor ou gestor.
 */
@RestController
@RequestMapping("/convites")
@RequiredArgsConstructor
public class ConviteController {
    private final PessoasDaInstituicao pessoas;

    public record Link(@NotBlank @Size(max = 128) String token) {}

    public record NovaConta(@NotBlank @Size(max = 128) String token, @Size(max = 255) String nome,
                            @Size(max = 30) String telefone, Long matricula, @Size(max = 200) String senha) {
        @Override
        public String toString() {
            return "NovaConta[]";
        }
    }

    @GetMapping
    public Minha minha(ContaAutenticada conta) {
        return pessoas.minha(conta);
    }

    @PostMapping("/{id}/aceitar")
    public Minha aceitar(ContaAutenticada conta, @PathVariable long id) {
        return pessoas.aceitar(conta, id);
    }

    @PostMapping("/{id}/recusar")
    public Minha recusar(ContaAutenticada conta, @PathVariable long id) {
        return pessoas.recusar(conta, id);
    }

    @PostMapping("/sair")
    public Minha sair(ContaAutenticada conta) {
        return pessoas.sair(conta);
    }

    @PostMapping("/abrir")
    public Aberto abrir(@RequestBody @Valid Link link) {
        return pessoas.abrir(link.token()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Convite não encontrado."));
    }

    @PostMapping("/cadastro")
    public Aberto cadastrar(@RequestBody @Valid NovaConta c) {
        return pessoas.cadastrar(new Cadastro(c.token(), c.nome(), c.telefone(), c.matricula(), c.senha()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Convite não encontrado."));
    }
}
