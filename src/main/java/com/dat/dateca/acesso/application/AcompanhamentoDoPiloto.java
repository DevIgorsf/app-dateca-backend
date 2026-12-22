package com.dat.dateca.acesso.application;

import com.dat.dateca.acesso.application.RegistroPiloto.Faixa;
import com.dat.dateca.acesso.application.RegistroPiloto.Participacao;
import com.dat.dateca.acesso.application.RegistroPiloto.Resposta;
import com.dat.dateca.acesso.application.RegistroPiloto.Uso;
import com.dat.dateca.acesso.domain.ConflitoDeAcesso;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Piloto da M5: uso e erros relatados dos participantes e a pesquisa de disposição a pagar. Participa quem tem
 * liberação vigente de um plano marcado como piloto. A pesquisa aparece uma vez, a partir do sétimo dia.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AcompanhamentoDoPiloto {
    public static final int DIAS_ATE_A_PESQUISA = 7;
    static final int FAIXAS_MAXIMAS = 10;

    private final RegistroPiloto registro;
    private final Clock clock;

    public record Participante(long conta, String plano, Instant inicio, Instant fim, long diasAtivos, boolean ativoNaSemana,
                               long questoes, long simulados, long relatos, LocalDate ultimoDia, String resposta) {}

    public record Distribuicao(Long faixa, String rotulo, long respostas) {}

    public record Comentario(String faixa, String texto, Instant data) {}

    public record Painel(Instant calculadoEm, long participantes, long ativosNaSemana, long questoes, long simulados,
                         long relatos, long respostas, List<Distribuicao> distribuicao, List<Comentario> comentarios,
                         List<Participante> contas, boolean faixasEditaveis) {}

    public record Pesquisa(boolean pendente, List<Faixa> faixas) {}

    @Transactional(readOnly = true)
    public Painel painel() {
        Instant agora = clock.instant();
        LocalDate hoje = LocalDate.ofInstant(agora, clock.getZone());
        var respostas = registro.respostas().stream().collect(Collectors.toMap(Resposta::usuario, Function.identity()));
        var contas = participantes(agora).stream().map(p -> {
            Uso uso = registro.uso(p.usuario(), LocalDate.ofInstant(p.inicio(), clock.getZone()), hoje.minusDays(6));
            Resposta r = respostas.get(p.usuario());
            return new Participante(p.usuario(), p.nomePlano(), p.inicio(), p.fim(), uso.diasAtivos(), uso.ativoNaSemana(),
                    uso.questoes(), uso.simulados(), uso.relatos(), uso.ultimoDia(),
                    r == null ? null : r.faixa() == null ? "Preferiu não responder" : r.rotulo());
        }).toList();
        var faixas = registro.faixas();
        var distribuicao = new ArrayList<Distribuicao>();
        for (Faixa f : faixas)
            distribuicao.add(new Distribuicao(f.id(), f.rotulo(), respostas.values().stream().filter(r -> Objects.equals(r.faixa(), f.id())).count()));
        distribuicao.add(new Distribuicao(null, "Preferiu não responder", respostas.values().stream().filter(r -> r.faixa() == null).count()));
        var comentarios = respostas.values().stream().filter(r -> r.comentario() != null && !r.comentario().isBlank())
                .sorted(Comparator.comparing(Resposta::respondidaEm).reversed())
                .map(r -> new Comentario(r.faixa() == null ? "Preferiu não responder" : r.rotulo(), r.comentario(), r.respondidaEm()))
                .toList();
        return new Painel(agora, contas.size(), contas.stream().filter(Participante::ativoNaSemana).count(),
                contas.stream().mapToLong(Participante::questoes).sum(), contas.stream().mapToLong(Participante::simulados).sum(),
                contas.stream().mapToLong(Participante::relatos).sum(), respostas.size(), distribuicao, comentarios,
                contas, respostas.isEmpty());
    }

    public List<Faixa> substituirFaixas(List<String> rotulos) {
        var limpos = rotulos.stream().map(String::strip).toList();
        if (limpos.size() < 2 || limpos.size() > FAIXAS_MAXIMAS || limpos.stream().anyMatch(r -> r.isEmpty() || r.length() > 60))
            throw new ConflitoDeAcesso("Informe de 2 a " + FAIXAS_MAXIMAS + " faixas, cada uma com até 60 caracteres.");
        if (new HashSet<>(limpos.stream().map(String::toLowerCase).toList()).size() != limpos.size())
            throw new ConflitoDeAcesso("Há faixas repetidas.");
        registro.substituirFaixas(limpos);
        return registro.faixas();
    }

    @Transactional(readOnly = true)
    public Pesquisa pesquisa(ContaAutenticada conta) {
        boolean pendente = elegivel(conta).isPresent() && registro.resposta(conta.contaId()).isEmpty();
        return new Pesquisa(pendente, pendente ? registro.faixas() : List.of());
    }

    /** {@code faixa} nula registra que a pessoa preferiu não responder. */
    public void responder(ContaAutenticada conta, Long faixa, String comentario) {
        var participacao = elegivel(conta).orElseThrow(() -> new ConflitoDeAcesso("A pesquisa não está disponível para esta conta."));
        if (faixa != null && registro.faixas().stream().noneMatch(f -> f.id() == faixa))
            throw new ConflitoDeAcesso("A faixa escolhida não existe mais. Atualize a página.");
        String texto = comentario == null || comentario.isBlank() ? null : comentario.strip();
        if (!registro.responder(conta.contaId(), participacao.plano(), faixa, texto))
            throw new ConflitoDeAcesso("Você já respondeu a pesquisa. Obrigado!");
    }

    private Optional<Participacao> elegivel(ContaAutenticada conta) {
        if (conta == null || conta.papel() != Papel.STUDENT) return Optional.empty();
        Instant agora = clock.instant();
        Instant limite = agora.minus(Duration.ofDays(DIAS_ATE_A_PESQUISA));
        return participantes(agora).stream()
                .filter(p -> p.usuario() == conta.contaId() && !p.inicio().isAfter(limite)).findFirst();
    }

    /** Uma linha por conta: vale a liberação mais antiga, que marca o início no piloto. */
    private List<Participacao> participantes(Instant agora) {
        var porConta = new LinkedHashMap<Long, Participacao>();
        registro.participacoes(agora).stream().sorted(Comparator.comparing(Participacao::inicio))
                .forEach(p -> porConta.putIfAbsent(p.usuario(), p));
        return List.copyOf(porConta.values());
    }
}
