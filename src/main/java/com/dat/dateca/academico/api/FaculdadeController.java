package com.dat.dateca.academico.api;

import com.dat.dateca.academico.application.CatalogoDeFaculdades;
import com.dat.dateca.academico.application.CatalogoDeFaculdades.Escolha;
import com.dat.dateca.academico.application.CatalogoDeFaculdades.Item;
import com.dat.dateca.academico.application.CatalogoDeFaculdades.Opcao;
import com.dat.dateca.academico.application.RegistroFaculdades.Dados;
import com.dat.dateca.academico.application.RegistroFaculdades.Situacao;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Faculdade do aluno e catálogo de faculdades. Em SecurityConfigurations, a busca e a escolha são do aluno e
 * {@code /faculdades/catalogo} é da administração.
 */
@RestController
@RequiredArgsConstructor
public class FaculdadeController {
    private final CatalogoDeFaculdades catalogo;

    public record Cadastro(@NotBlank @Size(max = 160) String nome, @Size(max = 30) String sigla,
                           @Size(max = 80) String cidade, @Size(max = 2) String uf) {
        Dados dados() {
            return new Dados(nome, sigla, cidade, uf);
        }
    }

    /** Uma faculdade do catálogo ou uma sugestão, nunca as duas. */
    public record Pedido(Long faculdade, @Valid Cadastro sugestao) {
    }

    public record Juncao(@NotNull Long destino) {
    }

    @GetMapping("/faculdades")
    public List<Opcao> buscar(@RequestParam(required = false) String busca) {
        return catalogo.buscar(busca);
    }

    @GetMapping("/aluno/faculdade")
    public Escolha minha(ContaAutenticada conta) {
        return catalogo.minha(conta);
    }

    @PutMapping("/aluno/faculdade")
    public Escolha escolher(ContaAutenticada conta, @RequestBody @Valid Pedido pedido) {
        if ((pedido.faculdade() == null) == (pedido.sugestao() == null)) {
            throw new RequisicaoInvalidaException("Escolha uma faculdade da lista ou sugira outra.");
        }
        return pedido.faculdade() != null ? catalogo.escolher(conta, pedido.faculdade())
                : catalogo.sugerir(conta, pedido.sugestao().dados());
    }

    @DeleteMapping("/aluno/faculdade")
    public Escolha sair(ContaAutenticada conta) {
        return catalogo.sair(conta);
    }

    @GetMapping("/faculdades/catalogo")
    public List<Item> listar(@RequestParam(required = false) Situacao situacao) {
        return catalogo.listar(situacao);
    }

    @PostMapping("/faculdades/catalogo")
    @ResponseStatus(HttpStatus.CREATED)
    public Item criar(@RequestBody @Valid Cadastro cadastro) {
        return catalogo.criar(cadastro.dados());
    }

    @PutMapping("/faculdades/catalogo/{id}")
    public Item editar(@PathVariable long id, @RequestBody @Valid Cadastro cadastro) {
        return catalogo.editar(id, cadastro.dados());
    }

    @PostMapping("/faculdades/catalogo/{id}/aprovar")
    public Item aprovar(@PathVariable long id, @RequestBody @Valid Cadastro cadastro) {
        return catalogo.aprovar(id, cadastro.dados());
    }

    @PostMapping("/faculdades/catalogo/{id}/juntar")
    public Item juntar(@PathVariable long id, @RequestBody @Valid Juncao juncao) {
        return catalogo.juntar(id, juncao.destino());
    }

    @DeleteMapping("/faculdades/catalogo/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable long id) {
        catalogo.excluir(id);
    }
}
