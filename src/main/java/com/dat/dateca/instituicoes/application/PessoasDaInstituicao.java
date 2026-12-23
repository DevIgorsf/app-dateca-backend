package com.dat.dateca.instituicoes.application;

import com.dat.dateca.academico.contracts.CadastroDeProfessores;
import com.dat.dateca.academico.contracts.PerfilAcademico;
import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.academico.contracts.VinculosAcademicos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.comunicacao.contracts.Email;
import com.dat.dateca.comunicacao.contracts.EntregaEmail;
import com.dat.dateca.identidade.contracts.AcessoContas;
import com.dat.dateca.identidade.contracts.CadastroDeContas;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.SituacaoAcesso;
import com.dat.dateca.instituicoes.domain.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Gestores, convites, aceite e saída (M6, entrega I2). A administração e os gestores convidam por e-mail; a pessoa aceita
 * no aplicativo com a conta daquele e-mail, ou cria a conta pelo link. Um convite pendente reserva a vaga até vencer,
 * ser recusado ou cancelado; a saída libera a vaga. A vaga aceita dá o acesso do contrato, que o módulo Acesso lê em
 * {@link com.dat.dateca.instituicoes.contracts.VagasInstitucionais} (I3).
 */
@Service
@RequiredArgsConstructor
public class PessoasDaInstituicao {
    static final int CONVITES = 100;
    static final int GESTORES = 10;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegistroInstituicoes instituicoes;
    private final RegistroPessoas pessoas;
    private final EntregaEmail correio;
    private final EnvioAvisos avisos;
    private final VinculosAcademicos vinculos;
    private final AcessoContas acessos;
    private final CadastroDeContas contas;
    private final CadastroDeProfessores professores;
    private final Turmas turmas;
    private final Clock clock;
    private final SecureRandom aleatorio = new SecureRandom();

    @Value("${DATECA_CLIENT_URL:http://localhost:4200}")
    private String appAluno;
    @Value("${DATECA_ADMIN_URL:http://localhost:4201}")
    private String painel;

    public record Vagas(int total, int ocupadas) {}

    public record Pessoa(long id, PapelNaInstituicao papel, String nome, String email, Instant entrouEm) {}

    public record ConviteItem(long id, PapelNaInstituicao papel, String email, Convite.Estado estado, Instant criadoEm,
                              Instant expiraEm) {}

    /** Vagas são nulas sem contrato vigente. */
    public record Pessoas(long instituicao, String nome, Instituicao.Situacao situacao, Vagas professores, Vagas alunos,
                          LocalDate contratoAte, List<Pessoa> membros, List<ConviteItem> convites) {}

    public record MeuConvite(long id, String instituicao, PapelNaInstituicao papel, Instant expiraEm) {}

    /** {@code acessoAte} é o último dia do contrato vigente, nulo para o gestor e sem contrato vigente. */
    public record Participacao(long instituicao, String nome, PapelNaInstituicao papel, Instant desde, LocalDate acessoAte) {}

    public record Minha(Participacao participacao, List<MeuConvite> convites) {}

    public record Aberto(String instituicao, PapelNaInstituicao papel, String email, Convite.Estado estado, Instant expiraEm) {}

    public record Cadastro(String token, String nome, String telefone, Long matricula, String senha) {
        @Override
        public String toString() {
            return "Cadastro[]";
        }
    }

    // ---------- administração e gestão ----------

    @Transactional(readOnly = true)
    public Optional<Pessoas> pessoas(long instituicao) {
        return instituicoes.instituicao(instituicao).map(this::pessoas);
    }

    /** Instituição que a conta gerencia agora. */
    @Transactional(readOnly = true)
    public long instituicaoDoGestor(ContaAutenticada conta) {
        return pessoas.participacao(conta.contaId()).filter(m -> m.papel() == PapelNaInstituicao.GESTOR)
                .map(Membro::instituicao).orElseThrow(ForaDaGestao::new);
    }

    @Transactional
    public Optional<Pessoas> convidar(long id, String informado, PapelNaInstituicao papel, long autor) {
        String email = Convite.email(informado);
        return instituicoes.reservar(id).map(inst -> {
            if (inst.situacao() != Instituicao.Situacao.ATIVA)
                throw new ConflitoInstitucional("Reative a instituição antes de convidar pessoas.");
            var agora = clock.instant();
            var membros = pessoas.membros(id);
            var reservando = pessoas.pendentes(id).stream().filter(c -> c.reserva(agora)).toList();
            if (membros.stream().anyMatch(m -> m.email().equals(email)))
                throw new ConflitoInstitucional("Essa pessoa já participa da instituição.");
            if (reservando.stream().anyMatch(c -> c.email().equals(email)))
                throw new ConflitoInstitucional("Já há um convite pendente para esse e-mail.");
            long doPapel = membros.stream().filter(m -> m.papel() == papel).count()
                    + reservando.stream().filter(c -> c.papel() == papel).count();
            if (papel.ocupaVaga()) {
                var contrato = vigente(id).orElseThrow(() ->
                        new ConflitoInstitucional("A instituição não tem contrato vigente para ocupar vagas."));
                int total = papel == PapelNaInstituicao.PROFESSOR ? contrato.vagasProfessor() : contrato.vagasAluno();
                if (doPapel >= total)
                    throw new ConflitoInstitucional("Não há vaga de " + papel.rotulo() + " livre: o contrato tem " + total
                            + ", ocupadas por participantes ou reservadas por convites pendentes.");
            } else if (doPapel >= GESTORES) {
                throw new ConflitoInstitucional("A instituição já tem " + GESTORES + " gestores ou convites de gestor.");
            }
            String token = token();
            var expira = agora.plus(Convite.PRAZO);
            var convite = pessoas.criar(id, papel, email, digest(token), expira, autor);
            instituicoes.registrar(id, autor, "CONVIDAR", "", convite.resumo());
            enviar(inst, convite, token);
            return pessoas(inst);
        });
    }

    @Transactional
    public Optional<Pessoas> cancelar(long id, long conviteId, long autor) {
        return instituicoes.reservar(id).flatMap(inst -> pessoas.convite(conviteId).filter(c -> c.instituicao() == id).map(c -> {
            if (c.situacao() != Convite.Situacao.PENDENTE)
                throw new ConflitoInstitucional("O convite já foi respondido ou cancelado.");
            pessoas.responder(c.id(), Convite.Situacao.CANCELADO, clock.instant(), null);
            instituicoes.registrar(id, autor, "CANCELAR_CONVITE", c.resumo(), "Cancelado");
            return pessoas(inst);
        }));
    }

    /** O gestor não remove a si mesmo: usa a saída, que exige outro gestor. */
    @Transactional
    public Optional<Pessoas> remover(long id, long membroId, long autor, boolean peloGestor) {
        return instituicoes.reservar(id).flatMap(inst -> pessoas.membro(membroId).filter(m -> m.instituicao() == id).map(m -> {
            if (peloGestor && m.conta() == autor)
                throw new ConflitoInstitucional("Para deixar a gestão, use Sair da instituição.");
            pessoas.sair(m.id(), Membro.Saida.REMOVIDO, autor, clock.instant());
            deixarTurmas(m, autor);
            instituicoes.registrar(id, autor, "REMOVER", m.resumo(), "Removido");
            return pessoas(inst);
        }));
    }

    // ---------- a própria conta ----------

    @Transactional(readOnly = true)
    public Minha minha(ContaAutenticada conta) {
        var agora = clock.instant();
        var participacao = pessoas.participacao(conta.contaId()).map(m -> new Participacao(m.instituicao(),
                instituicoes.instituicao(m.instituicao()).map(Instituicao::nome).orElse(""), m.papel(), m.entrouEm(),
                m.papel().ocupaVaga() ? vigente(m.instituicao()).map(Contrato::fim).orElse(null) : null)).orElse(null);
        var papel = papel(conta);
        var email = email(conta);
        if (papel.isEmpty() || email.isEmpty()) return new Minha(participacao, List.of());
        var convites = pessoas.pendentesPara(email.get(), papel.get()).stream().filter(c -> c.reserva(agora))
                .flatMap(c -> instituicoes.instituicao(c.instituicao())
                        .filter(i -> i.situacao() == Instituicao.Situacao.ATIVA)
                        .map(i -> new MeuConvite(c.id(), i.nome(), c.papel(), c.expiraEm())).stream())
                .toList();
        return new Minha(participacao, convites);
    }

    @Transactional
    public Minha aceitar(ContaAutenticada conta, long conviteId) {
        var convite = doDestinatario(conta, conviteId);
        aceitar(convite, conta.contaId(), nome(conta, convite.email()));
        return minha(conta);
    }

    @Transactional
    public Minha recusar(ContaAutenticada conta, long conviteId) {
        var convite = doDestinatario(conta, conviteId);
        instituicoes.reservar(convite.instituicao());
        var atual = pessoas.convite(conviteId).orElseThrow();
        if (atual.situacao() != Convite.Situacao.PENDENTE)
            throw new ConflitoInstitucional("O convite já foi respondido ou cancelado.");
        pessoas.responder(atual.id(), Convite.Situacao.RECUSADO, clock.instant(), conta.contaId());
        instituicoes.registrar(atual.instituicao(), conta.contaId(), "RECUSAR", atual.resumo(), "Recusado");
        return minha(conta);
    }

    @Transactional
    public Minha sair(ContaAutenticada conta) {
        var atual = pessoas.participacao(conta.contaId())
                .orElseThrow(() -> new ConflitoInstitucional("Sua conta não participa de nenhuma instituição."));
        instituicoes.reservar(atual.instituicao());
        var membro = pessoas.membro(atual.id()).orElseThrow(() -> new ConflitoInstitucional("Você já saiu da instituição."));
        if (membro.papel() == PapelNaInstituicao.GESTOR && pessoas.membros(membro.instituicao()).stream()
                .noneMatch(m -> m.papel() == PapelNaInstituicao.GESTOR && m.id() != membro.id()))
            throw new ConflitoInstitucional("Você é o único gestor. Convide outro gestor antes de sair.");
        pessoas.sair(membro.id(), Membro.Saida.SAIU, conta.contaId(), clock.instant());
        deixarTurmas(membro, conta.contaId());
        instituicoes.registrar(membro.instituicao(), conta.contaId(), "SAIR", membro.resumo(), "Saiu");
        return minha(conta);
    }

    // ---------- link do e-mail ----------

    @Transactional(readOnly = true)
    public Optional<Aberto> abrir(String token) {
        return pessoas.conviteDoToken(digest(token)).map(this::aberto);
    }

    /** Cria a conta pelo link e aceita o convite. O aluno cria a conta pelo cadastro do aplicativo. */
    @Transactional
    public Optional<Aberto> cadastrar(Cadastro pedido) {
        return pessoas.conviteDoToken(digest(pedido.token())).map(encontrado -> {
            instituicoes.reservar(encontrado.instituicao());
            var convite = pessoas.convite(encontrado.id()).orElseThrow();
            pendente(convite);
            String nome = texto(pedido.nome(), 255, "Informe seu nome, com até 255 caracteres.");
            senha(pedido.senha());
            long conta = switch (convite.papel()) {
                case ALUNO -> throw new ConflitoInstitucional("Crie sua conta pelo cadastro do aplicativo e aceite o convite depois de entrar.");
                case PROFESSOR -> {
                    String telefone = texto(pedido.telefone(), 30, "Informe seu telefone, com até 30 caracteres.");
                    if (pedido.matricula() == null || pedido.matricula() <= 0 || pedido.matricula() > 999_999_999_999_999_999L)
                        throw new ConflitoInstitucional("Informe a matrícula só com números.");
                    try {
                        yield professores.cadastrar(pedido.matricula(), nome, telefone, convite.email(), pedido.senha());
                    } catch (CadastroDeProfessores.MatriculaEmUso e) {
                        throw new ConflitoInstitucional(e.getMessage());
                    }
                }
                case GESTOR -> {
                    if (contas.loginEmUso(convite.email()))
                        throw new ConflitoInstitucional("Já existe uma conta com esse e-mail. Entre com ela para aceitar o convite.");
                    yield contas.criarGestor(convite.email(), pedido.senha());
                }
            };
            aceitar(convite, conta, nome);
            return aberto(pessoas.convite(convite.id()).orElseThrow());
        });
    }

    // ---------- regras comuns ----------

    private void aceitar(Convite encontrado, long conta, String nome) {
        var inst = instituicoes.reservar(encontrado.instituicao()).orElseThrow();
        var convite = pessoas.convite(encontrado.id()).orElseThrow();
        pendente(convite);
        if (inst.situacao() != Instituicao.Situacao.ATIVA)
            throw new ConflitoInstitucional("A instituição não está ativa. Fale com a gestão dela.");
        if (convite.papel().ocupaVaga() && vigente(inst.id()).isEmpty())
            throw new ConflitoInstitucional("A instituição está sem contrato vigente. Fale com a gestão dela.");
        if (pessoas.participacao(conta).isPresent())
            throw new ConflitoInstitucional("Sua conta já participa de uma instituição. Saia dela antes de aceitar.");
        var agora = clock.instant();
        var membro = pessoas.entrar(convite, conta, nome, agora);
        pessoas.responder(convite.id(), Convite.Situacao.ACEITO, agora, conta);
        instituicoes.registrar(inst.id(), conta, "ACEITAR", "", membro.resumo());
        var gestores = pessoas.membros(inst.id()).stream()
                .filter(m -> m.papel() == PapelNaInstituicao.GESTOR && m.conta() != conta).map(Membro::conta).toList();
        avisos.enviarAsContas(gestores, new Aviso(CategoriaAviso.CONVITE_ACEITO, "Convite aceito",
                nome + " entrou em " + inst.nome() + " como " + convite.papel().rotulo() + ".", "/admin/minha-instituicao",
                "CONVITE:" + convite.id() + ":ACEITO"));
    }

    private void pendente(Convite convite) {
        switch (convite.estado(clock.instant())) {
            case PENDENTE -> { }
            case VENCIDO -> throw new ConflitoInstitucional("O convite venceu. Peça um novo à gestão da instituição.");
            case ACEITO -> throw new ConflitoInstitucional("O convite já foi aceito.");
            default -> throw new ConflitoInstitucional("O convite não está mais disponível.");
        }
    }

    /** O convite só é visto e respondido pela conta do mesmo papel e e-mail. */
    private Convite doDestinatario(ContaAutenticada conta, long conviteId) {
        var papel = papel(conta);
        var email = email(conta);
        return pessoas.convite(conviteId)
                .filter(c -> papel.filter(p -> p == c.papel()).isPresent() && email.filter(c.email()::equals).isPresent())
                .orElseThrow(() -> new ConflitoInstitucional("Convite não encontrado para a sua conta."));
    }

    private Optional<PapelNaInstituicao> papel(ContaAutenticada conta) {
        return Optional.ofNullable(switch (conta.papel()) {
            case STUDENT -> PapelNaInstituicao.ALUNO;
            case PROFESSOR -> PapelNaInstituicao.PROFESSOR;
            case GESTOR -> PapelNaInstituicao.GESTOR;
            case ADMIN -> null;
        });
    }

    /** E-mail do perfil do aluno ou do professor; o do gestor é o login. */
    private Optional<String> email(ContaAutenticada conta) {
        Optional<String> email = switch (conta.papel()) {
            case STUDENT -> Optional.ofNullable(vinculos.daConta(conta.contaId(), PerfilAcademico.ALUNO).email());
            case PROFESSOR -> Optional.ofNullable(vinculos.daConta(conta.contaId(), PerfilAcademico.PROFESSOR).email());
            case GESTOR -> acessos.consultar(conta.contaId()).map(SituacaoAcesso::login);
            case ADMIN -> Optional.empty();
        };
        return email.map(e -> e.strip().toLowerCase(Locale.ROOT)).filter(e -> !e.isEmpty());
    }

    private String nome(ContaAutenticada conta, String email) {
        Optional<String> nome = switch (conta.papel()) {
            case STUDENT -> vinculos.nome(conta.contaId(), PerfilAcademico.ALUNO);
            case PROFESSOR -> vinculos.nome(conta.contaId(), PerfilAcademico.PROFESSOR);
            default -> pessoas.ultimoNome(conta.contaId());
        };
        return nome.filter(n -> !n.isBlank()).orElse(email);
    }

    /** O aluno que deixa a vaga sai das turmas da instituição. O professor perde o acesso a elas em Acadêmico. */
    private void deixarTurmas(Membro membro, long autor) {
        if (membro.papel() == PapelNaInstituicao.ALUNO) turmas.encerrarMatriculasNaInstituicao(membro.instituicao(), membro.conta(), autor);
    }

    private Optional<Contrato> vigente(long instituicao) {
        var hoje = LocalDate.now(clock);
        return instituicoes.contratos(instituicao).stream().filter(c -> c.situacao(hoje) == Contrato.Situacao.VIGENTE).findFirst();
    }

    /** Professores e alunos que ocupam vaga agora: participantes e convites pendentes no prazo. */
    static int ocupadas(RegistroPessoas pessoas, long instituicao, PapelNaInstituicao papel, Instant agora) {
        return (int) (pessoas.membros(instituicao).stream().filter(m -> m.papel() == papel).count()
                + pessoas.pendentes(instituicao).stream().filter(c -> c.papel() == papel && c.reserva(agora)).count());
    }

    private Pessoas pessoas(Instituicao inst) {
        var agora = clock.instant();
        var contrato = vigente(inst.id());
        var membros = pessoas.membros(inst.id()).stream()
                .map(m -> new Pessoa(m.id(), m.papel(), m.nome(), m.email(), m.entrouEm())).toList();
        var convites = pessoas.convites(inst.id(), CONVITES).stream().filter(c -> c.situacao() != Convite.Situacao.ACEITO)
                .map(c -> new ConviteItem(c.id(), c.papel(), c.email(), c.estado(agora), c.criadoEm(), c.expiraEm())).toList();
        var professores = contrato.map(c -> new Vagas(c.vagasProfessor(),
                ocupadas(pessoas, inst.id(), PapelNaInstituicao.PROFESSOR, agora))).orElse(null);
        var alunos = contrato.map(c -> new Vagas(c.vagasAluno(),
                ocupadas(pessoas, inst.id(), PapelNaInstituicao.ALUNO, agora))).orElse(null);
        return new Pessoas(inst.id(), inst.nome(), inst.situacao(), professores, alunos,
                contrato.map(Contrato::fim).orElse(null), membros, convites);
    }

    private Aberto aberto(Convite c) {
        String nome = instituicoes.instituicao(c.instituicao()).map(Instituicao::nome).orElse("");
        return new Aberto(nome, c.papel(), c.email(), c.estado(clock.instant()), c.expiraEm());
    }

    private void enviar(Instituicao inst, Convite convite, String token) {
        String base = convite.papel() == PapelNaInstituicao.ALUNO ? appAluno : painel;
        String validade = DIA.format(convite.expiraEm().atZone(clock.getZone()));
        String corpo = inst.nome() + " convidou você para participar como " + convite.papel().rotulo() + " no DATECA.\n"
                + "O convite vale até " + validade + ". Abra o link para aceitar ou recusar:\n"
                + base + "/convite#token=" + token + "\n"
                + "Se você não esperava este convite, ignore a mensagem.";
        try {
            correio.enviar(new Email(convite.email(), "DATECA • Convite de " + inst.nome(), corpo));
        } catch (RuntimeException e) {
            LoggerFactory.getLogger("dateca.audit").warn("event=institution_invite_delivery_failed institution={}", inst.id());
            throw new EnvioIndisponivel();
        }
    }

    private static String texto(String valor, int limite, String erro) {
        String t = valor == null ? "" : valor.strip();
        if (t.isEmpty() || t.length() > limite) throw new ConflitoInstitucional(erro);
        return t;
    }

    private static void senha(String senha) {
        if (senha == null || senha.isBlank() || senha.length() < 12 || senha.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ConflitoInstitucional("Use uma senha de pelo menos 12 caracteres e no máximo 72 bytes.");
    }

    private String token() {
        byte[] bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String digest(String token) {
        try {
            var hash = MessageDigest.getInstance("SHA-256").digest((token == null ? "" : token).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
