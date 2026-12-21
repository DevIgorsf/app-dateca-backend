package com.dat.dateca.domain.prova;

import java.util.stream.Stream;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import com.dat.dateca.questoes.contracts.BancoReutilizavel;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.questoes.contracts.Classificacoes;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.QuestoesAvulsas;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MontagemProvaService {
    private final ProvaRepository provas;
    private final ProvaQuestaoRepository questoes;
    private final QuestoesAvulsas avulsas;
    private final BancoReutilizavel banco;
    private final SegmentosDoBanco segmentos;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final Classificacoes classificacoes;
    private final CorrecoesPublicadas correcoes;

    public record Item(@NotNull OrigemQuestao origem, @NotBlank String id) {}
    public record Pedido(@NotBlank @Size(max = 255) String titulo,
                         @NotBlank @Size(max = 255) String disciplina, @NotNull PointsEnum dificuldade,
                         @Min(1) @Max(Prova.DURACAO_MAXIMA_MINUTOS) Integer duracaoMinutos,
                         LocalDate dataAbertura, LocalDate dataEncerramento, boolean gabaritoAoFinal,
                         @NotNull Boolean embaralharAlternativas,
                         @NotEmpty @Size(max = 100) List<@NotNull @Valid Item> questoes) {}
    public record Publicada(UUID id, String titulo, int totalQuestoes) {}

    @Transactional
    public Publicada publicar(Pedido pedido, ContaAutenticada usuario) {
        var prova = montar(pedido,usuario,VisibilidadeProva.TODOS);
        eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        return new Publicada(prova.getId(), prova.getTitulo(), prova.getQuestoes().size());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Prova montarParaTurma(Pedido pedido, ContaAutenticada usuario) {
        return montar(pedido,usuario,VisibilidadeProva.TURMA);
    }

    private Prova montar(Pedido pedido, ContaAutenticada usuario, VisibilidadeProva visibilidade) {
        if (usuario.papel() != Papel.ADMIN && usuario.papel() != Papel.PROFESSOR) throw new ProvaAccessDeniedException();
        var fim = pedido.dataEncerramento();
        if (pedido.gabaritoAoFinal() && fim == null) throw new ProvaInvalidaException("Informe o encerramento do modo prova.");
        if (fim != null && (fim.isBefore(LocalDate.now(clock))
                || (pedido.dataAbertura() != null && fim.isBefore(pedido.dataAbertura())))) {
            throw new ProvaInvalidaException("Confira as datas da prova.");
        }
        var idsProva = new HashSet<UUID>();
        var idsAvulsas = new HashSet<Long>();
        for (Item item : pedido.questoes()) {
            try {
                boolean nova = item.origem() == OrigemQuestao.PROVA ? idsProva.add(UUID.fromString(item.id()))
                        : idsAvulsas.add(Long.valueOf(item.id()));
                if (!nova) throw new ProvaInvalidaException("Questão repetida.");
            } catch (IllegalArgumentException e) {
                throw new ProvaInvalidaException("Identificador de questão inválido.");
            }
        }

        banco.autorizar(usuario, Stream.concat(idsProva.stream(), idsAvulsas.stream()).map(Object::toString).toList());
        var liberados = segmentos.liberados();
        var deProvas = questoes.findAllById(idsProva).stream()
                .collect(Collectors.toMap(ProvaQuestao::getId, Function.identity()));
        var soltas = avulsas.porId(idsAvulsas);
        var form = new ProvaForm(pedido.titulo().trim(), null, pedido.disciplina().trim(), pedido.dificuldade(),
                null, List.of(), pedido.dataAbertura(), null, fim, null, visibilidade, null,
                pedido.duracaoMinutos(), pedido.gabaritoAoFinal());
        var criador = UUID.nameUUIDFromBytes(("dateca:usuario:" + usuario.contaId()).getBytes(StandardCharsets.UTF_8));
        var prova = new Prova(form, criador, true);
        prova.registrarMontagem(usuario.contaId(), pedido.embaralharAlternativas());
        for (Item item : pedido.questoes()) {
            int ordem = prova.getQuestoes().size();
            ProvaQuestao copia;
            if (item.origem() == OrigemQuestao.PROVA) {
                var q = deProvas.get(UUID.fromString(item.id()));
                if (q.getProva().ocultaPeloSegmento(liberados)) {
                    throw new ProvaInvalidaException("Questão " + (ordem + 1) + ": o segmento ainda está em rascunho. Ative-o antes de usar a questão.");
                }
                var dados = correcoes.paraCopia(q);
                copia = new ProvaQuestao(prova, new ProvaQuestaoForm(dados.texto(), q.getAlternativeA(),
                        q.getAlternativeB(), q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE(),
                        dados.correta(), q.getComment()), ordem);
                copia.vincularOrigem(q.getOrigem());
                copia.getImagens().addAll(q.getImagens());
            } else {
                var q = soltas.get(Long.valueOf(item.id()));
                copia = new ProvaQuestao(prova, new ProvaQuestaoForm(q.enunciado(), q.alternativas().get(0),
                        q.alternativas().get(1), q.alternativas().get(2), q.alternativas().get(3),
                        q.alternativas().get(4), q.gabarito(), null), ordem);
                copia.getImagens().addAll(q.imagens());
            }
            int alternativas = 0;
            for (char letra = 'A'; letra <= 'E'; letra++) if (copia.possuiAlternativa(letra)) alternativas++;
            if (copia.getStatement() == null || copia.getStatement().isBlank() || alternativas < 2
                    || copia.getCorrectAnswer() == null || !copia.possuiAlternativa(copia.getCorrectAnswer())) {
                throw new ProvaInvalidaException("Questão " + (ordem + 1) + " incompleta ou sem gabarito válido.");
            }
            prova.getQuestoes().add(copia);
        }
        provas.saveAndFlush(prova);
        for (int n=0;n<pedido.questoes().size();n++) {
            classificacoes.copiar(pedido.questoes().get(n).id(),prova.getQuestoes().get(n).getId());
        }
        return prova;
    }
}
