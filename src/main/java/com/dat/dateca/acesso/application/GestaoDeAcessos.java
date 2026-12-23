package com.dat.dateca.acesso.application;

import com.dat.dateca.acesso.application.RegistroAcessos.Alvo;
import com.dat.dateca.acesso.application.RegistroAcessos.Evento;
import com.dat.dateca.acesso.domain.*;
import com.dat.dateca.acesso.domain.Direitos.Concedido;
import com.dat.dateca.acesso.domain.Direitos.Origem;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.instituicoes.contracts.VagasInstitucionais;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Planos sem pagamento, liberação manual e diagnóstico de acesso (etapas B1 e B2 de docs/roadmap/cobranca.md). A vaga
 * aceita numa instituição soma o acesso do contrato (M6, entrega I3), e o membro de um grupo recebe os planos em grupo
 * do titular ({@link GruposDoPlano}).
 * A política está em observação: o consumo é medido e comparado com os limites, mas nenhuma operação é negada.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class GestaoDeAcessos {
    static final int HISTORICO = 50;
    static final int ANOS_DE_PRAZO = 2;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegistroAcessos registro;
    private final ConsumoDeRecursos consumo;
    private final VagasInstitucionais vagas;
    private final RegistroGrupos grupos;
    private final Clock clock;

    public record BeneficioItem(Recurso recurso, String rotulo, Janela janela, Modo modo, Integer limite) {
        static BeneficioItem de(Beneficio b) {
            return new BeneficioItem(b.recurso(), b.recurso().rotulo(), b.recurso().janela(), b.modo(), b.limite());
        }
    }

    public record PlanoItem(long id, Publico publico, String nome, String descricao, boolean gratuito, boolean ativo,
                            boolean piloto, boolean grupo, long revisao, List<BeneficioItem> beneficios, List<Long> segmentos, long contas) {}

    /** {@code piloto} e {@code grupo} nulos mantêm a marcação atual. */
    public record Edicao(String nome, String descricao, boolean ativo, Boolean piloto, Boolean grupo, long revisao, List<Beneficio> beneficios,
                         Set<Long> segmentos) {}

    public record RecursoDaConta(Recurso recurso, String rotulo, Janela janela, Modo modo, Integer limite,
                                 long consumo, Instant desde, Instant renovaEm, Origem origem, boolean excedido,
                                 Modo modoGratuito, Integer limiteGratuito, boolean excedidoNoGratuito) {}

    public record SegmentoDaConta(long id, String nome, List<Origem> origens) {}

    /** Vaga numa instituição. Sem contrato vigente, {@code vigente} é falso e a vaga não dá acesso. {@code fim} é exclusivo. */
    public record VagaDaConta(long id, String nome, boolean vigente, Instant fim) {}

    public record ConcessaoItem(long id, long plano, String nomePlano, Concessao.Tipo tipo, String situacao,
                                String motivo, Instant inicio, Instant fim, Long autor, Instant revogadaEm,
                                Long revogadaPor, String motivoRevogacao) {}

    /** Por que a conta tem o acesso que tem. Na versão do próprio usuário, motivos e autores ficam de fora. */
    public record Diagnostico(long conta, Publico publico, Instant criadaEm, boolean observacao,
                              List<RecursoDaConta> recursos, List<SegmentoDaConta> segmentos,
                              List<ConcessaoItem> concessoes, List<Evento> historico,
                              VagaDaConta instituicao) {}

    public record Liberacao(long plano, LocalDate ate, String motivo) {}

    /** Quantas contas passariam do limite do gratuito no período atual e quantas mantêm o acesso por concessão. */
    public record Simulacao(Instant calculadaEm, List<Linha> linhas) {
        public record Linha(Publico publico, Recurso recurso, String rotulo, Janela janela, Modo modo, Integer limite,
                            long contas, long acimaDoGratuito, long cobertasPorConcessao, long operacoesAcima) {}
    }

    @Transactional(readOnly = true)
    public List<PlanoItem> planos() {
        Instant agora = clock.instant();
        var contas = registro.contasPorPublico();
        var vigentes = new HashMap<Long, Long>();
        for (Publico p : Publico.values())
            registro.vigentes(p, agora).values().forEach(lista -> lista.stream().map(Concessao::plano).distinct()
                    .forEach(plano -> vigentes.merge(plano, 1L, Long::sum)));
        return registro.planos().stream().map(p -> item(p, p.gratuito() ? contas.getOrDefault(p.publico(), 0L)
                : vigentes.getOrDefault(p.id(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public List<Evento> historicoDoPlano(long id) {
        return registro.historico(Alvo.PLANO, id, HISTORICO);
    }

    public PlanoItem criar(Publico publico, String nome, String descricao, long autor) {
        var criado = registro.criar(Plano.novo(nome, descricao, registro.gratuito(publico)));
        registro.registrar(Alvo.PLANO, criado.id(), autor, "CRIAR", "", criado.resumo(registro.segmentos()));
        return item(criado, 0);
    }

    /** @return vazio se o plano não existe */
    public Optional<PlanoItem> editar(long id, Edicao e, long autor) {
        return registro.reservarPlano(id).map(atual -> {
            var nomes = registro.segmentos();
            if (!nomes.keySet().containsAll(e.segmentos())) throw new ConflitoDeAcesso("Um dos segmentos escolhidos não existe mais. Atualize a página.");
            var novo = atual.editar(e.nome(), e.descricao(), e.ativo(), e.piloto() == null ? atual.piloto() : e.piloto(),
                    e.grupo() == null ? atual.grupo() : e.grupo(),
                    e.beneficios(), e.segmentos(), e.revisao());
            registro.salvar(novo);
            registro.registrar(Alvo.PLANO, id, autor, "EDITAR", atual.resumo(nomes), novo.resumo(nomes));
            return planos().stream().filter(p -> p.id() == id).findFirst().orElseThrow();
        });
    }

    /** @return falso se o plano não existe */
    public boolean excluir(long id, long autor) {
        var atual = registro.reservarPlano(id);
        atual.ifPresent(p -> {
            if (p.gratuito()) throw new ConflitoDeAcesso("O plano gratuito é a base das contas e não pode ser excluído.");
            registro.excluir(id);
            registro.registrar(Alvo.PLANO, id, autor, "EXCLUIR", p.resumo(registro.segmentos()), "");
        });
        return atual.isPresent();
    }

    /** Diagnóstico para a administração. Cria a conta comercial de quem ainda não tem: o cadastro nasce gratuito. */
    public Optional<Diagnostico> conta(long usuario) {
        return conta(usuario, true);
    }

    /** O plano e o consumo de quem está logado. A administração fica fora do catálogo. */
    public Optional<Diagnostico> meu(ContaAutenticada usuario) {
        if (usuario == null || (usuario.papel() != Papel.STUDENT && usuario.papel() != Papel.PROFESSOR)) return Optional.empty();
        return conta(usuario.contaId(), false);
    }

    public Optional<Diagnostico> liberar(long usuario, Liberacao pedido, long autor) {
        var conta = contaComercial(usuario);
        if (conta.isEmpty()) return Optional.empty();
        var plano = registro.planos().stream().filter(p -> p.id() == pedido.plano()).findFirst()
                .orElseThrow(() -> new ConflitoDeAcesso("O plano escolhido não existe mais. Atualize a página."));
        if (plano.gratuito()) throw new ConflitoDeAcesso("Toda conta já tem o plano gratuito.");
        if (!plano.ativo()) throw new ConflitoDeAcesso("O plano " + plano.nome() + " está inativo e não aceita novas liberações.");
        if (plano.publico() != conta.get().publico()) throw new ConflitoDeAcesso("O plano " + plano.nome() + " é de outro público.");
        if (plano.grupo() && grupos.titularDe(usuario).isPresent())
            throw new ConflitoDeAcesso("A conta faz parte do grupo de outro aluno. Ela precisa sair do grupo antes de receber um plano em grupo.");
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.ofInstant(agora, clock.getZone());
        if (pedido.ate().isBefore(hoje) || pedido.ate().isAfter(hoje.plusYears(ANOS_DE_PRAZO)))
            throw new ConflitoDeAcesso("Escolha um prazo entre hoje e " + DATA.format(hoje.plusYears(ANOS_DE_PRAZO)) + ".");
        var repetida = registro.concessoes(usuario).stream()
                .filter(c -> c.plano() == plano.id() && c.tipo() == Concessao.Tipo.MANUAL && c.vigente(agora)).findFirst();
        if (repetida.isPresent())
            throw new ConflitoDeAcesso("A conta já tem o plano " + plano.nome() + " até " + ate(repetida.get().fim())
                    + ". Revogue a liberação atual para mudar o prazo.");
        // O último dia escolhido vale inteiro.
        Instant fim = pedido.ate().plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        String motivo = pedido.motivo().strip();
        registro.conceder(new Concessao(0, usuario, plano.id(), Concessao.Tipo.MANUAL, motivo, agora, fim, autor,
                null, null, null));
        registro.registrar(Alvo.CONTA, usuario, autor, "LIBERAR", "", plano.nome() + " até " + DATA.format(pedido.ate()) + " · " + motivo);
        return conta(usuario, true);
    }

    public Optional<Diagnostico> revogar(long usuario, long concessao, String motivo, long autor) {
        if (contaComercial(usuario).isEmpty()) return Optional.empty();
        Instant agora = clock.instant();
        var atual = registro.concessoes(usuario).stream().filter(c -> c.id() == concessao).findFirst()
                .orElseThrow(() -> new ConflitoDeAcesso("A liberação não pertence a esta conta. Atualize a ficha."));
        if (atual.tipo() == Concessao.Tipo.LEGADO)
            throw new ConflitoDeAcesso("A transição só termina com decisão e aviso prévio às contas. Essa rotina ainda não existe.");
        if (atual.revogadaEm() != null || !(atual.vigente(agora) || agora.isBefore(atual.inicio())))
            throw new ConflitoDeAcesso("A liberação já terminou.");
        String plano = registro.planos().stream().filter(p -> p.id() == atual.plano()).map(Plano::nome).findFirst().orElse("Plano");
        registro.revogar(concessao, agora, autor, motivo.strip());
        registro.registrar(Alvo.CONTA, usuario, autor, "REVOGAR", plano + " até " + ate(atual.fim()), "Revogada · " + motivo.strip());
        return conta(usuario, true);
    }

    @Transactional(readOnly = true)
    public Simulacao simulacao() {
        Instant agora = clock.instant();
        ZonedDateTime hoje = agora.atZone(clock.getZone());
        var planos = registro.planos().stream().collect(Collectors.toMap(Plano::id, Function.identity()));
        var contas = registro.contasPorPublico();
        var linhas = new ArrayList<Simulacao.Linha>();
        for (Publico publico : Publico.values()) {
            Plano gratuito = registro.gratuito(publico);
            var vigentes = registro.vigentes(publico, agora);
            var vagasDasContas = new HashMap<Long, Optional<Direitos.Vaga>>();
            var titularesDasContas = new HashMap<Long, List<Concedido>>();
            for (Recurso r : Recurso.de(publico)) {
                Beneficio base = gratuito.beneficio(r);
                long acima = 0, cobertas = 0, operacoes = 0;
                ZonedDateTime inicio = r.janela().inicio(hoje);
                for (var uso : consumo.porConta(r, inicio == null ? null : inicio.toInstant()).entrySet()) {
                    if (!base.excedidoPor(uso.getValue())) continue;
                    acima++;
                    var concedidos = vigentes.getOrDefault(uso.getKey(), List.of()).stream()
                            .map(c -> new Concedido(c, planos.get(c.plano()))).toList();
                    var ocupada = vagasDasContas.computeIfAbsent(uso.getKey(), c -> vaga(c, agora)).orElse(null);
                    var doTitular = titularesDasContas.computeIfAbsent(uso.getKey(), c -> doTitular(c, planos));
                    Beneficio efetivo = Direitos.de(gratuito, concedidos, ocupada, doTitular, agora).recurso(r).beneficio();
                    if (efetivo.excedidoPor(uso.getValue())) operacoes += uso.getValue() - efetivo.permitidas();
                    else cobertas++;
                }
                linhas.add(new Simulacao.Linha(publico, r, r.rotulo(), r.janela(), base.modo(), base.limite(),
                        contas.getOrDefault(publico, 0L), acima, cobertas, operacoes));
            }
        }
        return new Simulacao(agora, linhas);
    }

    private Optional<RegistroAcessos.Conta> contaComercial(long usuario) {
        return registro.papel(usuario).map(papel -> switch (papel) {
            case "STUDENT" -> Publico.ALUNO;
            case "PROFESSOR" -> Publico.PROFESSOR;
            case "GESTOR" -> throw new ConflitoDeAcesso("O gestor de instituição fica fora do catálogo de planos.");
            default -> throw new ConflitoDeAcesso("A administração fica fora do catálogo de planos.");
        }).map(publico -> registro.garantirConta(usuario, publico));
    }

    private Optional<Diagnostico> conta(long usuario, boolean completo) {
        return contaComercial(usuario).map(conta -> {
            Instant agora = clock.instant();
            ZonedDateTime hoje = agora.atZone(clock.getZone());
            var planos = registro.planos().stream().collect(Collectors.toMap(Plano::id, Function.identity()));
            Plano gratuito = registro.gratuito(conta.publico());
            var concessoes = registro.concessoes(usuario);
            var participacao = vagas.daConta(usuario, agora).filter(v -> publico(v) == conta.publico());
            var direitos = Direitos.de(gratuito, concessoes.stream().map(c -> new Concedido(c, planos.get(c.plano()))).toList(),
                    participacao.flatMap(v -> vaga(v, agora)).orElse(null), doTitular(usuario, planos), agora);
            var recursos = direitos.recursos().stream().map(d -> {
                ZonedDateTime inicio = d.recurso().janela().inicio(hoje);
                ZonedDateTime fim = d.recurso().janela().fim(hoje);
                long usado = consumo.da(usuario, d.recurso(), inicio == null ? null : inicio.toInstant());
                Beneficio base = gratuito.beneficio(d.recurso());
                return new RecursoDaConta(d.recurso(), d.recurso().rotulo(), d.recurso().janela(), d.beneficio().modo(),
                        d.beneficio().limite(), usado, inicio == null ? null : inicio.toInstant(),
                        fim == null ? null : fim.toInstant(), d.origem(), d.beneficio().excedidoPor(usado),
                        base.modo(), base.limite(), base.excedidoPor(usado));
            }).toList();
            var nomes = registro.segmentos();
            var segmentos = direitos.segmentos().entrySet().stream()
                    .map(s -> new SegmentoDaConta(s.getKey(), nomes.getOrDefault(s.getKey(), "#" + s.getKey()), s.getValue())).toList();
            var itens = concessoes.stream().map(c -> {
                String plano = Optional.ofNullable(planos.get(c.plano())).map(Plano::nome).orElse("Plano");
                return completo
                        ? new ConcessaoItem(c.id(), c.plano(), plano, c.tipo(), c.situacao(agora), c.motivo(), c.inicio(),
                                c.fim(), c.autor(), c.revogadaEm(), c.revogadaPor(), c.motivoRevogacao())
                        : new ConcessaoItem(c.id(), c.plano(), plano, c.tipo(), c.situacao(agora), null, c.inicio(),
                                c.fim(), null, c.revogadaEm(), null, null);
            }).toList();
            return new Diagnostico(usuario, conta.publico(), conta.criadaEm(), true, recursos, segmentos, itens,
                    completo ? registro.historico(Alvo.CONTA, usuario, HISTORICO) : List.of(),
                    participacao.map(v -> new VagaDaConta(v.instituicao(), v.nome(), v.vigente(agora), v.fim())).orElse(null));
        });
    }

    /** Concessões do titular do grupo de que a conta é membro. Direitos escolhe as que o grupo compartilha. */
    private List<Concedido> doTitular(long usuario, Map<Long, Plano> planos) {
        return grupos.titularDe(usuario).map(t -> registro.concessoes(t).stream()
                .map(c -> new Concedido(c, planos.get(c.plano()))).toList()).orElse(List.of());
    }

    /** A vaga da conta, se o contrato está vigente. */
    private Optional<Direitos.Vaga> vaga(long usuario, Instant agora) {
        return vagas.daConta(usuario, agora).flatMap(v -> vaga(v, agora));
    }

    private static Optional<Direitos.Vaga> vaga(VagasInstitucionais.Vaga v, Instant agora) {
        return v.vigente(agora) ? Optional.of(new Direitos.Vaga(v.instituicao(), v.nome(), publico(v), v.fim(), v.segmentos()))
                : Optional.empty();
    }

    private static Publico publico(VagasInstitucionais.Vaga v) {
        return v.tipo() == VagasInstitucionais.Tipo.PROFESSOR ? Publico.PROFESSOR : Publico.ALUNO;
    }

    private String ate(Instant fim) {
        // O fim é exclusivo: o último dia de acesso é o anterior.
        return fim == null ? "sem prazo" : DATA.format(fim.atZone(clock.getZone()).toLocalDate().minusDays(1));
    }

    private static PlanoItem item(Plano p, long contas) {
        return new PlanoItem(p.id(), p.publico(), p.nome(), p.descricao(), p.gratuito(), p.ativo(), p.piloto(), p.grupo(), p.revisao(),
                p.beneficios().values().stream().map(BeneficioItem::de).toList(),
                p.segmentos().stream().sorted().toList(), contas);
    }
}
