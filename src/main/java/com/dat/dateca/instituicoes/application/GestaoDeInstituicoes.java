package com.dat.dateca.instituicoes.application;

import com.dat.dateca.instituicoes.application.RegistroInstituicoes.Evento;
import com.dat.dateca.instituicoes.domain.ConflitoInstitucional;
import com.dat.dateca.instituicoes.domain.Contrato;
import com.dat.dateca.instituicoes.domain.Instituicao;
import com.dat.dateca.instituicoes.domain.PapelNaInstituicao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Cadastro de instituições e contratos pela administração (M6, entrega I1). Sem pagamento. */
@Service
@RequiredArgsConstructor
public class GestaoDeInstituicoes {
    static final int HISTORICO = 50;

    private final RegistroInstituicoes registro;
    private final RegistroPessoas pessoas;
    private final Clock clock;

    public record Segmento(long id, String nome) {}

    public record ContratoItem(long id, Contrato.Situacao situacao, LocalDate inicio, LocalDate fim, int vagasProfessor,
                               int vagasAluno, List<Segmento> segmentos, String observacao, Instant encerradoEm,
                               Long encerradoPor, String motivoEncerramento) {}

    public record Item(long id, String nome, String documento, Instituicao.Situacao situacao, Instant criadaEm,
                       ContratoItem vigente, ContratoItem proximo) {}

    public record Ficha(Item instituicao, List<ContratoItem> contratos, List<Evento> historico) {}

    public record Pedido(LocalDate inicio, LocalDate fim, int vagasProfessor, int vagasAluno, Set<Long> segmentos, String observacao) {}

    @Transactional(readOnly = true)
    public List<Item> listar() {
        var nomes = registro.segmentos();
        var hoje = hoje();
        var porInstituicao = registro.contratos().stream().collect(Collectors.groupingBy(Contrato::instituicao));
        return registro.instituicoes().stream()
                .map(i -> item(i, porInstituicao.getOrDefault(i.id(), List.of()), nomes, hoje)).toList();
    }

    @Transactional(readOnly = true)
    public Optional<Ficha> ficha(long id) {
        return registro.instituicao(id).map(this::ficha);
    }

    @Transactional
    public Ficha criar(String nome, String documento, long autor) {
        var criada = registro.criar(Instituicao.nova(nome, documento), autor);
        registro.registrar(criada.id(), autor, "CRIAR", "", criada.resumo());
        return ficha(criada);
    }

    @Transactional
    public Optional<Ficha> editar(long id, String nome, String documento, Instituicao.Situacao situacao, long autor) {
        return registro.reservar(id).map(atual -> {
            var nova = atual.editar(nome, documento, situacao);
            if (nova.situacao() == Instituicao.Situacao.INATIVA && atual.situacao() == Instituicao.Situacao.ATIVA
                    && registro.contratos(id).stream().anyMatch(c -> c.situacao(hoje()) != Contrato.Situacao.ENCERRADO))
                throw new ConflitoInstitucional("Encerre os contratos vigentes e agendados antes de inativar a instituição.");
            if (!nova.equals(atual)) {
                registro.salvar(nova);
                registro.registrar(id, autor, "EDITAR", atual.resumo(), nova.resumo());
            }
            return ficha(nova);
        });
    }

    @Transactional
    public Optional<Ficha> novoContrato(long id, Pedido p, long autor) {
        return registro.reservar(id).map(inst -> {
            if (inst.situacao() != Instituicao.Situacao.ATIVA)
                throw new ConflitoInstitucional("Reative a instituição antes de cadastrar um contrato.");
            var contrato = new Contrato(0, id, p.inicio(), p.fim(), p.vagasProfessor(), p.vagasAluno(), p.segmentos(),
                    p.observacao(), null, null, null);
            if (contrato.fim().isBefore(hoje())) throw new ConflitoInstitucional("O contrato já terminaria no passado.");
            conferir(contrato, registro.contratos(id));
            var criado = registro.criar(contrato, autor);
            registro.registrar(id, autor, "CONTRATAR", "", criado.resumo(registro.segmentos()));
            return ficha(inst);
        });
    }

    @Transactional
    public Optional<Ficha> editarContrato(long id, long contratoId, Pedido p, long autor) {
        return registro.reservar(id).flatMap(inst -> contrato(id, contratoId).map(atual -> {
            var hoje = hoje();
            var situacao = atual.situacao(hoje);
            if (situacao == Contrato.Situacao.ENCERRADO) throw new ConflitoInstitucional("Um contrato encerrado não muda. Cadastre um novo.");
            if (situacao == Contrato.Situacao.VIGENTE && !p.inicio().equals(atual.inicio()))
                throw new ConflitoInstitucional("O primeiro dia de um contrato vigente não muda.");
            var novo = atual.editar(p.inicio(), p.fim(), p.vagasProfessor(), p.vagasAluno(), p.segmentos(), p.observacao());
            if (novo.fim().isBefore(hoje))
                throw new ConflitoInstitucional("Para terminar o contrato antes do previsto, use Encerrar.");
            if (situacao == Contrato.Situacao.VIGENTE) vagasOcupadas(id, novo);
            conferir(novo, registro.contratos(id).stream().filter(c -> c.id() != contratoId).toList());
            if (!novo.equals(atual)) {
                var nomes = registro.segmentos();
                registro.salvar(novo);
                registro.registrar(id, autor, "EDITAR_CONTRATO", atual.resumo(nomes), novo.resumo(nomes));
            }
            return ficha(inst);
        }));
    }

    @Transactional
    public Optional<Ficha> encerrar(long id, long contratoId, String motivo, long autor) {
        String texto = motivo == null ? "" : motivo.strip();
        if (texto.isEmpty() || texto.length() > 300) throw new ConflitoInstitucional("Informe o motivo, com até 300 caracteres.");
        return registro.reservar(id).flatMap(inst -> contrato(id, contratoId).map(atual -> {
            if (atual.situacao(hoje()) == Contrato.Situacao.ENCERRADO) throw new ConflitoInstitucional("O contrato já está encerrado.");
            registro.salvar(atual.encerrar(clock.instant(), autor, texto));
            registro.registrar(id, autor, "ENCERRAR", atual.resumo(registro.segmentos()), "Encerrado · " + texto);
            return ficha(inst);
        }));
    }

    @Transactional(readOnly = true)
    public List<Evento> historico(long id) {
        return registro.historico(id, HISTORICO);
    }

    private Optional<Contrato> contrato(long instituicao, long id) {
        return registro.contratos(instituicao).stream().filter(c -> c.id() == id).findFirst();
    }

    private void vagasOcupadas(long id, Contrato novo) {
        var agora = clock.instant();
        int professores = PessoasDaInstituicao.ocupadas(pessoas, id, PapelNaInstituicao.PROFESSOR, agora);
        int alunos = PessoasDaInstituicao.ocupadas(pessoas, id, PapelNaInstituicao.ALUNO, agora);
        if (novo.vagasProfessor() < professores) throw reducao(professores, "professor", "professores");
        if (novo.vagasAluno() < alunos) throw reducao(alunos, "aluno", "alunos");
    }

    private static ConflitoInstitucional reducao(int ocupadas, String um, String varios) {
        return new ConflitoInstitucional("Há " + ocupadas + " " + (ocupadas == 1 ? um : varios)
                + " entre participantes e convites pendentes. Remova pessoas ou cancele convites antes de reduzir as vagas.");
    }

    private void conferir(Contrato contrato, List<Contrato> outros) {
        var nomes = registro.segmentos();
        if (!nomes.keySet().containsAll(contrato.segmentos())) throw new ConflitoInstitucional("Um dos segmentos não existe mais. Atualize a página.");
        outros.stream().filter(c -> c.ocupa(contrato.inicio(), contrato.fim())).findFirst().ifPresent(c -> {
            throw new ConflitoInstitucional("O período coincide com o contrato de " + c.periodo() + ". Ajuste as datas ou encerre aquele contrato.");
        });
    }

    private Ficha ficha(Instituicao i) {
        var nomes = registro.segmentos();
        var hoje = hoje();
        var contratos = registro.contratos(i.id());
        var itens = contratos.stream().sorted(Comparator.comparing(Contrato::inicio).reversed())
                .map(c -> contratoItem(c, nomes, hoje)).toList();
        return new Ficha(item(i, contratos, nomes, hoje), itens, registro.historico(i.id(), HISTORICO));
    }

    private static Item item(Instituicao i, List<Contrato> contratos, Map<Long, String> nomes, LocalDate hoje) {
        var vigente = contratos.stream().filter(c -> c.situacao(hoje) == Contrato.Situacao.VIGENTE).findFirst()
                .map(c -> contratoItem(c, nomes, hoje)).orElse(null);
        var proximo = contratos.stream().filter(c -> c.situacao(hoje) == Contrato.Situacao.AGENDADO)
                .min(Comparator.comparing(Contrato::inicio)).map(c -> contratoItem(c, nomes, hoje)).orElse(null);
        return new Item(i.id(), i.nome(), i.documento(), i.situacao(), i.criadaEm(), vigente, proximo);
    }

    private static ContratoItem contratoItem(Contrato c, Map<Long, String> nomes, LocalDate hoje) {
        var segmentos = c.segmentos().stream().map(s -> new Segmento(s, nomes.getOrDefault(s, "#" + s)))
                .sorted(Comparator.comparing(Segmento::nome)).toList();
        return new ContratoItem(c.id(), c.situacao(hoje), c.inicio(), c.fim(), c.vagasProfessor(), c.vagasAluno(), segmentos,
                c.observacao(), c.encerradoEm(), c.encerradoPor(), c.motivoEncerramento());
    }

    private LocalDate hoje() {
        return LocalDate.now(clock);
    }
}
