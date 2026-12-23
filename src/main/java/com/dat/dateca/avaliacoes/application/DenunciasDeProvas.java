package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.avisos.contracts.Aviso;
import com.dat.dateca.avisos.contracts.CategoriaAviso;
import com.dat.dateca.avisos.contracts.EnvioAvisos;
import com.dat.dateca.domain.prova.ConvocacoesDoAluno;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaInvalidaException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.social.contracts.Amizades;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** Denúncias de provas criadas por alunos e a decisão da administração: retirar, arquivar ou restaurar. */
@Service
@RequiredArgsConstructor
public class DenunciasDeProvas {
    public enum Motivo {
        OFENSIVO("Conteúdo ofensivo ou impróprio"),
        ERRADA("Questão ou gabarito errado"),
        COPIA("Cópia de material protegido"),
        PROPAGANDA("Propaganda ou spam"),
        OUTRO("Outro motivo");

        private final String rotulo;

        Motivo(String rotulo) {
            this.rotulo = rotulo;
        }

        public String rotulo() {
            return rotulo;
        }
    }

    public record Pedido(@NotNull Motivo motivo, @Size(max = 500) String detalhe) {}

    public record Retirada(@NotBlank @Size(max = 500) String motivo) {}

    /** Provas denunciadas, as com denúncias pendentes primeiro. */
    public record Fila(List<ProvaDenunciada> provas) {}

    /** @param desafio aberta a todos; senão, só aos amigos do autor */
    public record ProvaDenunciada(UUID id, String titulo, String autor, boolean desafio, String status, int questoes,
                                  long participantes, boolean retirada, String retiradaMotivo,
                                  LocalDateTime retiradaEm, long pendentes, List<Item> denuncias) {}

    public record Item(String aluno, String motivo, String detalhe, LocalDateTime criadaEm, String situacao) {}

    private final RegistroDenuncias registro;
    private final ConvocacoesDoAluno convocacoes;
    private final Amizades amizades;
    private final PerfisDeAlunos alunos;
    private final EnvioAvisos avisos;
    private final Clock clock;

    @Transactional
    public void denunciar(UUID provaId, Pedido pedido, UUID aluno) {
        if (aluno == null) throw new ProvaAccessDeniedException("Apenas alunos denunciam provas");
        Prova prova = registro.prova(provaId).orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada"));
        prova.exigirVisivelPara(aluno, () -> convocacoes.provas(aluno).contains(provaId),
                () -> amizades.amigos(prova.getCriadorId(), aluno));
        if (!prova.isDeAluno()) {
            throw new ProvaConflitoException("Esta prova é da administração ou de um professor. Para apontar um erro, use Relatar problema na questão.");
        }
        if (prova.getCriadorId().equals(aluno)) throw new ProvaConflitoException("Você não pode denunciar a própria prova.");
        String detalhe = pedido.detalhe() == null || pedido.detalhe().isBlank() ? null : pedido.detalhe().strip();
        if (pedido.motivo() == Motivo.OUTRO && detalhe == null) throw new ProvaInvalidaException("Conte o que aconteceu.");
        if (!registro.registrar(new RegistroDenuncias.Denuncia(provaId, aluno, pedido.motivo(), detalhe,
                LocalDateTime.now(clock), RegistroDenuncias.Situacao.PENDENTE))) {
            throw new ProvaConflitoException("Você já denunciou esta prova. A administração vai analisar.");
        }
        avisos.enviarAoPapel(Papel.ADMIN, new Aviso(CategoriaAviso.DENUNCIA_DE_PROVA, "Prova denunciada",
                prova.getTitulo() + ": " + pedido.motivo().rotulo() + ".", "/admin/denuncias",
                "DENUNCIA:" + provaId + ":" + LocalDate.now(clock)));
    }

    @Transactional(readOnly = true)
    public Fila listar() {
        var porProva = registro.todas().stream().collect(Collectors.groupingBy(RegistroDenuncias.Denuncia::prova,
                LinkedHashMap::new, Collectors.toList()));
        var lidas = registro.provas(porProva.keySet());
        var pessoas = new HashSet<UUID>();
        lidas.forEach(p -> pessoas.add(p.getCriadorId()));
        porProva.values().forEach(l -> l.forEach(d -> pessoas.add(d.aluno())));
        var nomes = alunos.nomes(pessoas);
        return new Fila(lidas.stream().map(p -> {
            var lista = porProva.get(p.getId());
            long pendentes = lista.stream().filter(d -> d.situacao() == RegistroDenuncias.Situacao.PENDENTE).count();
            return new ProvaDenunciada(p.getId(), p.getTitulo(), nomes.getOrDefault(p.getCriadorId(), "Aluno"),
                    p.isDesafio(), p.getStatusCalculado(clock), p.getQuestoes().size(),
                    registro.participantes(p.getId()), p.isRetirada(), p.getRetiradaMotivo(), p.getRetiradaEm(),
                    pendentes, lista.stream().map(d -> new Item(nomes.getOrDefault(d.aluno(), "Aluno"),
                            d.motivo().rotulo(), d.detalhe(), d.criadaEm(), d.situacao().name())).toList());
        }).sorted(Comparator.comparing((ProvaDenunciada p) -> p.pendentes() == 0)
                .thenComparing(p -> p.denuncias().getFirst().criadaEm(), Comparator.reverseOrder())).toList());
    }

    /** Some para os participantes, que não podem continuar. O autor vê o motivo e recebe um aviso. */
    @Transactional
    public void retirar(UUID provaId, Retirada retirada, ContaAutenticada admin) {
        Prova prova = travar(provaId);
        var agora = LocalDateTime.now(clock);
        String motivo = retirada.motivo().strip();
        prova.retirar(motivo, admin.contaId(), agora);
        registro.resolverPendentes(provaId, RegistroDenuncias.Situacao.ACEITA, admin.contaId(), agora);
        avisos.enviar(List.of(prova.getCriadorId()), new Aviso(CategoriaAviso.PROVA_RETIRADA, "Prova retirada",
                prova.getTitulo() + " foi retirada pela administração. Motivo: " + motivo, "/client/provas",
                "RETIRADA:" + prova.getId() + ":" + agora));
    }

    @Transactional
    public void restaurar(UUID provaId) {
        travar(provaId).restaurar();
    }

    /** A prova continua disponível e as denúncias pendentes saem da fila. */
    @Transactional
    public void arquivar(UUID provaId, ContaAutenticada admin) {
        travar(provaId);
        if (registro.resolverPendentes(provaId, RegistroDenuncias.Situacao.ARQUIVADA, admin.contaId(),
                LocalDateTime.now(clock)) == 0) {
            throw new ProvaConflitoException("Não há denúncias pendentes nesta prova.");
        }
    }

    private Prova travar(UUID provaId) {
        return registro.travarProva(provaId).orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada"));
    }
}
