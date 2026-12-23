package com.dat.dateca.academico.application;

import com.dat.dateca.academico.application.RegistroFaculdades.ComAlunos;
import com.dat.dateca.academico.application.RegistroFaculdades.Dados;
import com.dat.dateca.academico.application.RegistroFaculdades.Faculdade;
import com.dat.dateca.academico.application.RegistroFaculdades.Situacao;
import com.dat.dateca.academico.contracts.AlunosDaConta;
import com.dat.dateca.academico.contracts.FaculdadesDosAlunos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.shared.erro.AcessoNegadoException;
import com.dat.dateca.shared.erro.ConflitoException;
import com.dat.dateca.shared.erro.NaoEncontradoException;
import com.dat.dateca.shared.erro.RequisicaoInvalidaException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Faculdades onde os alunos estudam ou se formaram. A administração mantém o catálogo. O aluno escolhe uma dele ou
 * sugere outra, que espera a aprovação. A administração aprova, corrige, junta a uma existente ou recusa, e só a
 * faculdade aprovada entra no placar.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CatalogoDeFaculdades implements FaculdadesDosAlunos {
    static final int RESULTADOS = 20;
    private static final Set<String> UFS = Set.of("AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT",
            "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");

    private final RegistroFaculdades registro;
    private final AlunosDaConta alunos;
    private final EnvioAvisos avisos;
    private final Clock clock;

    /** Para o aluno. {@code aprovada} é falso enquanto a sugestão espera a administração. */
    public record Opcao(long id, String nome, String sigla, String cidade, String uf, boolean aprovada) {
    }

    /** Sem faculdade, {@code faculdade} vem nula. */
    public record Escolha(Opcao faculdade) {
    }

    public record Item(long id, String nome, String sigla, String cidade, String uf, Situacao situacao, long alunos,
                       java.time.Instant criadaEm) {
    }

    @Transactional(readOnly = true)
    public List<Opcao> buscar(String texto) {
        String limpo = texto == null ? "" : texto.replaceAll("[%_\\\\]", " ").replaceAll("\\s+", " ").strip();
        return registro.buscarAtivas(limpo, RESULTADOS).stream().map(CatalogoDeFaculdades::opcao).toList();
    }

    @Transactional(readOnly = true)
    public Escolha minha(ContaAutenticada conta) {
        return escolha(aluno(conta));
    }

    public Escolha escolher(ContaAutenticada conta, long faculdade) {
        UUID aluno = aluno(conta);
        var escolhida = registro.porId(faculdade).filter(f -> f.situacao() == Situacao.ATIVA)
                .orElseThrow(() -> new NaoEncontradoException("Faculdade não encontrada."));
        trocar(aluno, escolhida.id());
        return escolha(aluno);
    }

    /** Se já existe uma faculdade com o mesmo nome, aprovada ou sugerida, o aluno fica com ela. */
    public Escolha sugerir(ContaAutenticada conta, Dados sugestao) {
        UUID aluno = aluno(conta);
        Dados dados = normalizar(sugestao);
        long id = registro.porNome(dados.nome()).map(Faculdade::id).orElseGet(() -> {
            long criada = registro.criar(dados, Situacao.SUGERIDA, aluno, clock.instant());
            avisos.enviarAoPapel(Papel.ADMIN, new Aviso(CategoriaAviso.FACULDADE_SUGERIDA, "Faculdade sugerida",
                    dados.nome() + (dados.uf() == null ? "" : " (" + dados.uf() + ")") + " aguarda aprovação no catálogo.", "/admin/faculdades",
                    "FACULDADE:" + criada));
            return criada;
        });
        trocar(aluno, id);
        return escolha(aluno);
    }

    public Escolha sair(ContaAutenticada conta) {
        UUID aluno = aluno(conta);
        trocar(aluno, null);
        return escolha(aluno);
    }

    @Transactional(readOnly = true)
    public List<Item> listar(Situacao situacao) {
        return registro.listar(situacao).stream().map(CatalogoDeFaculdades::item).toList();
    }

    public Item criar(Dados dados) {
        Dados limpos = normalizar(dados);
        exigirNomeLivre(limpos.nome(), null);
        long id = registro.criar(limpos, Situacao.ATIVA, null, clock.instant());
        return item(id);
    }

    public Item editar(long id, Dados dados) {
        travar(id);
        Dados limpos = normalizar(dados);
        exigirNomeLivre(limpos.nome(), id);
        registro.editar(id, limpos);
        return item(id);
    }

    /** Aprova a sugestão com os dados corrigidos pela administração. */
    public Item aprovar(long id, Dados dados) {
        var atual = travar(id);
        if (atual.situacao() == Situacao.ATIVA) throw new ConflitoException("Esta faculdade já está aprovada.");
        Dados limpos = normalizar(dados);
        exigirNomeLivre(limpos.nome(), id);
        registro.editar(id, limpos);
        registro.aprovar(id);
        return item(id);
    }

    /** Leva os alunos para o destino, que precisa estar aprovado, e apaga a origem. */
    public Item juntar(long id, long destino) {
        if (id == destino) throw new RequisicaoInvalidaException("Escolha outra faculdade para juntar.");
        travar(id);
        var alvo = travar(destino);
        if (alvo.situacao() != Situacao.ATIVA) {
            throw new ConflitoException("Junte a uma faculdade já aprovada.");
        }
        registro.moverAlunos(id, destino);
        registro.excluir(id);
        return item(destino);
    }

    /**
     * Recusa a sugestão ou apaga a faculdade. Quem a escolheu fica sem faculdade e pode escolher de novo. Uma
     * aprovada com alunos só sai juntando a outra, para ninguém perder a escolha sem motivo.
     */
    public void excluir(long id) {
        var atual = travar(id);
        long escolheram = registro.alunos(id);
        if (atual.situacao() == Situacao.ATIVA && escolheram > 0) {
            throw new ConflitoException(escolheram + (escolheram == 1 ? " aluno escolheu" : " alunos escolheram")
                    + " esta faculdade. Junte a outra em vez de excluir.");
        }
        registro.excluir(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, FaculdadesDosAlunos.Identificacao> aprovadas() {
        Map<Long, FaculdadesDosAlunos.Identificacao> aprovadas = new HashMap<>();
        registro.ativas().forEach(f -> aprovadas.put(f.id(), contrato(f)));
        return aprovadas;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Long> alunosDasAprovadas() {
        return registro.alunosDasAtivas();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DoAluno> doAluno(UUID aluno) {
        return registro.doAluno(aluno).flatMap(registro::porId)
                .map(f -> new DoAluno(contrato(f), f.situacao() == Situacao.ATIVA));
    }

    /** A sugestão que fica sem ninguém é apagada, para a fila do painel não juntar nomes abandonados. */
    private void trocar(UUID aluno, Long nova) {
        Optional<Long> anterior = registro.doAluno(aluno);
        registro.escolher(aluno, nova);
        anterior.filter(id -> !id.equals(nova)).flatMap(registro::travar)
                .filter(f -> f.situacao() == Situacao.SUGERIDA && registro.alunos(f.id()) == 0)
                .ifPresent(f -> registro.excluir(f.id()));
    }

    private Escolha escolha(UUID aluno) {
        return new Escolha(registro.doAluno(aluno).flatMap(registro::porId).map(CatalogoDeFaculdades::opcao)
                .orElse(null));
    }

    private UUID aluno(ContaAutenticada conta) {
        return alunos.alunoDaConta(conta)
                .orElseThrow(() -> new AcessoNegadoException("Apenas alunos informam a faculdade."));
    }

    private Faculdade travar(long id) {
        return registro.travar(id).orElseThrow(() -> new NaoEncontradoException("Faculdade não encontrada."));
    }

    private void exigirNomeLivre(String nome, Long propria) {
        registro.porNome(nome).filter(f -> propria == null || f.id() != propria).ifPresent(f -> {
            throw new ConflitoException("Já existe a faculdade " + f.nome() + ". Junte as duas em vez de repetir o nome.");
        });
    }

    private Item item(long id) {
        var f = registro.porId(id).orElseThrow();
        return new Item(f.id(), f.nome(), f.sigla(), f.cidade(), f.uf(), f.situacao(), registro.alunos(id), f.criadaEm());
    }

    static Dados normalizar(Dados dados) {
        String nome = texto(dados.nome());
        if (nome == null || nome.length() < 3) throw new RequisicaoInvalidaException("Informe o nome da faculdade.");
        if (nome.length() > 160) throw new RequisicaoInvalidaException("O nome passa de 160 caracteres.");
        String sigla = texto(dados.sigla());
        if (sigla != null && sigla.length() > 30) throw new RequisicaoInvalidaException("A sigla passa de 30 caracteres.");
        String cidade = texto(dados.cidade());
        if (cidade != null && cidade.length() > 80) throw new RequisicaoInvalidaException("A cidade passa de 80 caracteres.");
        String uf = texto(dados.uf());
        if (uf != null) {
            uf = uf.toUpperCase(Locale.ROOT);
            if (!UFS.contains(uf)) throw new RequisicaoInvalidaException("Informe a UF com duas letras, como SP.");
        }
        return new Dados(nome, sigla, cidade, uf);
    }

    private static String texto(String valor) {
        if (valor == null) return null;
        String limpo = valor.replaceAll("\\s+", " ").strip();
        return limpo.isEmpty() ? null : limpo;
    }

    private static Opcao opcao(Faculdade f) {
        return new Opcao(f.id(), f.nome(), f.sigla(), f.cidade(), f.uf(), f.situacao() == Situacao.ATIVA);
    }

    private static Item item(ComAlunos c) {
        var f = c.faculdade();
        return new Item(f.id(), f.nome(), f.sigla(), f.cidade(), f.uf(), f.situacao(), c.alunos(), f.criadaEm());
    }

    private static FaculdadesDosAlunos.Identificacao contrato(Faculdade f) {
        return new FaculdadesDosAlunos.Identificacao(f.id(), f.nome(), f.sigla(), f.uf());
    }
}
