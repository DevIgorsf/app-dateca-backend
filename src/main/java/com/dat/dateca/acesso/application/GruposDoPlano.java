package com.dat.dateca.acesso.application;

import com.dat.dateca.academico.contracts.PerfilAluno;
import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.acesso.application.RegistroAcessos.Alvo;
import com.dat.dateca.acesso.domain.*;
import com.dat.dateca.acesso.domain.Direitos.Concedido;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Plano em grupo: o aluno que recebeu a liberação de um plano em grupo compartilha os benefícios com até quatro colegas,
 * que entram pelo código dele. O direito do membro é calculado na consulta, em {@link GestaoDeAcessos}: termina com a
 * liberação do titular e volta com uma nova.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class GruposDoPlano {
    static final String LINK = "/client/plano";
    private static final int TENTATIVAS = 5;

    private final RegistroGrupos grupos;
    private final RegistroAcessos registro;
    private final PerfisDeAlunos perfis;
    private final EnvioAvisos avisos;
    private final Clock clock;
    private final RandomGenerator sorteio = new SecureRandom();

    public enum Posicao { TITULAR, MEMBRO }

    public record Integrante(long conta, String nome, boolean titular, Instant entrouEm) {}

    /**
     * {@code codigo} só aparece para o titular. {@code vigente} diz se o titular tem agora um plano em grupo; sem ele,
     * os membros ficam no grupo sem os benefícios. {@code fim} é exclusivo.
     */
    public record VisaoDoGrupo(Posicao posicao, String titular, List<String> planos, boolean vigente, Instant fim,
                               String codigo, int pessoas, int maximo, List<Integrante> integrantes) {}

    /** O que o aluno vê antes de entrar pelo link. */
    public record Convite(String titular, List<String> planos, boolean vigente, int pessoas, int maximo) {}

    /** O grupo do aluno. O titular com plano em grupo vigente ganha o grupo e o código na primeira consulta. */
    public Optional<VisaoDoGrupo> meu(long conta) {
        Instant agora = clock.instant();
        var titular = grupos.titularDe(conta);
        if (titular.isPresent()) return grupos.grupo(titular.get()).map(g -> visao(g, Posicao.MEMBRO, agora, false));
        var proprio = grupos.grupo(conta);
        if (proprio.isEmpty() && !compartilhadas(conta, agora).isEmpty()) proprio = Optional.of(criar(conta));
        return proprio.map(g -> visao(g, Posicao.TITULAR, agora, true));
    }

    /** Para a ficha da conta no painel, sem o código. */
    @Transactional(readOnly = true)
    public Optional<VisaoDoGrupo> daConta(long conta) {
        Instant agora = clock.instant();
        var titular = grupos.titularDe(conta);
        if (titular.isPresent()) return grupos.grupo(titular.get()).map(g -> visao(g, Posicao.MEMBRO, agora, false));
        return grupos.grupo(conta).map(g -> visao(g, Posicao.TITULAR, agora, false));
    }

    public Optional<Convite> convite(String codigo) {
        Instant agora = clock.instant();
        return Grupo.normalizar(codigo).flatMap(grupos::reservarPeloCodigo).map(g -> {
            var planos = compartilhadas(g.titular(), agora);
            return new Convite(primeiroNome(g.titular()), nomes(planos), !planos.isEmpty(), g.pessoas(), Grupo.PESSOAS);
        });
    }

    public VisaoDoGrupo entrar(long conta, String codigo) {
        String normal = Grupo.normalizar(codigo)
                .orElseThrow(() -> new ConflitoDeAcesso("Confira o código: ele tem " + Grupo.TAMANHO_DO_CODIGO + " letras e números."));
        registro.garantirConta(conta, Publico.ALUNO);
        Instant agora = clock.instant();
        var grupo = grupos.reservarPeloCodigo(normal)
                .orElseThrow(() -> new ConflitoDeAcesso("Nenhum grupo usa esse código. Peça o código atual ao titular."));
        if (grupo.titular() == conta) throw new ConflitoDeAcesso("Este é o seu próprio grupo. Compartilhe o código com os colegas.");
        var atual = grupos.titularDe(conta);
        if (atual.isPresent()) {
            if (atual.get() == grupo.titular()) throw new ConflitoDeAcesso("Você já faz parte deste grupo.");
            throw new ConflitoDeAcesso("Você já está no grupo de " + primeiroNome(atual.get()) + ". Saia dele antes de entrar em outro.");
        }
        if (!compartilhadas(conta, agora).isEmpty())
            throw new ConflitoDeAcesso("Você já tem um plano em grupo. Convide os colegas para o seu grupo.");
        grupos.reservar(conta).ifPresent(proprio -> {
            if (!proprio.membros().isEmpty())
                throw new ConflitoDeAcesso("O seu grupo ainda tem colegas. Remova-os antes de entrar em outro grupo.");
            grupos.excluir(conta);
        });
        var planos = compartilhadas(grupo.titular(), agora);
        if (planos.isEmpty()) throw new ConflitoDeAcesso("O plano deste grupo não está valendo agora. Fale com o titular.");
        var novo = grupo.admitir(conta, agora);
        grupos.salvarMembros(novo);
        String quem = nome(conta);
        registro.registrar(Alvo.CONTA, grupo.titular(), conta, "GRUPO_ENTRAR", "", quem + " entrou no grupo");
        registro.registrar(Alvo.CONTA, conta, conta, "GRUPO_ENTRAR", "", "Entrou no grupo de " + nome(grupo.titular()));
        avisar(grupo.titular(), new Aviso(CategoriaAviso.GRUPO_MEMBROS, "Novo colega no seu grupo",
                primeiroNome(conta) + " entrou no seu grupo. Agora são " + novo.pessoas() + " de " + Grupo.PESSOAS + " pessoas.",
                LINK, "GRUPO:" + grupo.titular() + ":ENTROU:" + conta + ":" + agora.toEpochMilli()));
        return visao(novo, Posicao.MEMBRO, agora, false);
    }

    public void sair(long conta) {
        long titular = grupos.titularDe(conta).orElseThrow(() -> new ConflitoDeAcesso("Você não faz parte de um grupo."));
        Instant agora = clock.instant();
        var grupo = grupos.reservar(titular).orElseThrow(() -> new ConflitoDeAcesso("Você não faz parte de um grupo."));
        var novo = grupo.remover(conta);
        grupos.salvarMembros(novo);
        registro.registrar(Alvo.CONTA, titular, conta, "GRUPO_SAIR", nome(conta) + " no grupo", "Saiu do grupo");
        registro.registrar(Alvo.CONTA, conta, conta, "GRUPO_SAIR", "No grupo de " + nome(titular), "Saiu do grupo");
        avisar(titular, new Aviso(CategoriaAviso.GRUPO_MEMBROS, "Um colega saiu do seu grupo",
                primeiroNome(conta) + " saiu do seu grupo. A vaga está livre para outro colega.",
                LINK, "GRUPO:" + titular + ":SAIU:" + conta + ":" + agora.toEpochMilli()));
    }

    public VisaoDoGrupo remover(long titular, long membro) {
        Instant agora = clock.instant();
        var grupo = grupos.reservar(titular).orElseThrow(() -> new ConflitoDeAcesso("Você ainda não tem um grupo."));
        var novo = grupo.remover(membro);
        grupos.salvarMembros(novo);
        registro.registrar(Alvo.CONTA, titular, titular, "GRUPO_REMOVER", nome(membro) + " no grupo", "Removido do grupo");
        registro.registrar(Alvo.CONTA, membro, titular, "GRUPO_REMOVER", "No grupo de " + nome(titular), "Removido do grupo");
        avisar(membro, new Aviso(CategoriaAviso.GRUPO_REMOVIDO, "Você saiu de um grupo",
                primeiroNome(titular) + " tirou você do grupo. O plano do grupo deixou de valer para você; o seu histórico continua.",
                LINK, "GRUPO:" + titular + ":REMOVEU:" + membro + ":" + agora.toEpochMilli()));
        return visao(novo, Posicao.TITULAR, agora, true);
    }

    /** O código anterior deixa de valer. Quem já entrou continua no grupo. */
    public VisaoDoGrupo novoCodigo(long titular) {
        Instant agora = clock.instant();
        var grupo = grupos.reservar(titular).orElseThrow(() -> new ConflitoDeAcesso("Você ainda não tem um grupo."));
        for (int i = 0; i < TENTATIVAS; i++) {
            String codigo = Grupo.novoCodigo(sorteio);
            if (grupos.trocarCodigo(titular, codigo)) {
                registro.registrar(Alvo.CONTA, titular, titular, "GRUPO_CODIGO", "", "Novo código do grupo");
                return visao(grupo.comCodigo(codigo), Posicao.TITULAR, agora, true);
            }
        }
        throw new IllegalStateException("Não foi possível sortear um código livre.");
    }

    private Grupo criar(long titular) {
        registro.garantirConta(titular, Publico.ALUNO);
        for (int i = 0; i < TENTATIVAS; i++) {
            grupos.criar(titular, Grupo.novoCodigo(sorteio));
            // Outra requisição do titular pode ter criado o grupo ao mesmo tempo.
            var criado = grupos.grupo(titular);
            if (criado.isPresent()) return criado.get();
        }
        throw new IllegalStateException("Não foi possível sortear um código livre.");
    }

    private List<Concedido> compartilhadas(long titular, Instant agora) {
        var planos = registro.planos().stream().collect(Collectors.toMap(Plano::id, Function.identity()));
        var concedidas = registro.concessoes(titular).stream().map(c -> new Concedido(c, planos.get(c.plano()))).toList();
        return Direitos.compartilhadas(concedidas, Publico.ALUNO, agora);
    }

    private VisaoDoGrupo visao(Grupo g, Posicao posicao, Instant agora, boolean comCodigo) {
        var planos = compartilhadas(g.titular(), agora);
        // Liberações manuais sempre têm fim; vale a que dura mais.
        Instant fim = planos.stream().map(c -> c.concessao().fim()).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
        var integrantes = new ArrayList<Integrante>();
        integrantes.add(new Integrante(g.titular(), nome(g.titular()), true, null));
        g.membros().stream().sorted(Comparator.comparing(Grupo.Membro::entrouEm))
                .forEach(m -> integrantes.add(new Integrante(m.conta(), nome(m.conta()), false, m.entrouEm())));
        return new VisaoDoGrupo(posicao, nome(g.titular()), nomes(planos), !planos.isEmpty(), fim,
                comCodigo ? g.codigo() : null, g.pessoas(), Grupo.PESSOAS, List.copyOf(integrantes));
    }

    private static List<String> nomes(List<Concedido> planos) {
        return planos.stream().map(c -> c.plano().nome()).distinct().sorted().toList();
    }

    private String nome(long conta) {
        return perfis.alunoVinculado(conta).flatMap(perfis::perfil).map(PerfilAluno::nome).orElse("Aluno");
    }

    private String primeiroNome(long conta) {
        return nome(conta).split(" ")[0];
    }

    private void avisar(long conta, Aviso aviso) {
        perfis.alunoVinculado(conta).ifPresent(aluno -> avisos.enviar(List.of(aluno), aviso));
    }
}
