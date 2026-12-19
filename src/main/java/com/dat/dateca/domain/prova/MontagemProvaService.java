package com.dat.dateca.domain.prova;

import com.dat.dateca.domain.question.PointsEnum;
import com.dat.dateca.domain.question.QuestaoBancoDTO.Origem;
import com.dat.dateca.domain.question.QuestionMultipleChoiceRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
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
    private final QuestionMultipleChoiceRepository avulsas;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;
    private final com.dat.dateca.domain.question.TaxonomiaService taxonomia;
    private final com.dat.dateca.domain.question.CorrecaoBanco correcoes;

    public record Item(@NotNull Origem origem, @NotBlank String id) {}
    public record Pedido(@NotBlank @Size(max = 255) String titulo,
                         @NotBlank @Size(max = 255) String disciplina, @NotNull PointsEnum dificuldade,
                         @Min(1) @Max(Prova.DURACAO_MAXIMA_MINUTOS) Integer duracaoMinutos,
                         LocalDate dataAbertura, LocalDate dataEncerramento, boolean gabaritoAoFinal,
                         @NotNull Boolean embaralharAlternativas,
                         @NotEmpty @Size(max = 100) List<@NotNull @Valid Item> questoes) {}
    public record Publicada(UUID id, String titulo, int totalQuestoes) {}

    @Transactional
    public Publicada publicar(Pedido pedido, User usuario) {
        var prova = montar(pedido,usuario,VisibilidadeProva.TODOS);
        eventos.publishEvent(new ProvaPublicadaEvent(prova.getId()));
        return new Publicada(prova.getId(), prova.getTitulo(), prova.getQuestoes().size());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public Prova montarParaTurma(Pedido pedido, User usuario) {
        return montar(pedido,usuario,VisibilidadeProva.TURMA);
    }

    private Prova montar(Pedido pedido, User usuario, VisibilidadeProva visibilidade) {
        boolean admin = usuario.getRoles() == RoleEnum.ADMIN;
        if (!admin && usuario.getRoles() != RoleEnum.PROFESSOR) throw new ProvaAccessDeniedException();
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
                boolean nova = item.origem() == Origem.PROVA ? idsProva.add(UUID.fromString(item.id()))
                        : idsAvulsas.add(Long.valueOf(item.id()));
                if (!nova) throw new ProvaInvalidaException("Questão repetida.");
            } catch (IllegalArgumentException e) {
                throw new ProvaInvalidaException("Identificador de questão inválido.");
            }
        }

        var deProvas = questoes.findAllById(idsProva).stream()
                .collect(Collectors.toMap(ProvaQuestao::getId, Function.identity()));
        var soltas = avulsas.findAllById(idsAvulsas).stream()
                .collect(Collectors.toMap(q -> q.getId(), Function.identity()));
        var form = new ProvaForm(pedido.titulo().trim(), null, pedido.disciplina().trim(), pedido.dificuldade(),
                null, List.of(), pedido.dataAbertura(), null, fim, null, visibilidade, null,
                pedido.duracaoMinutos(), pedido.gabaritoAoFinal());
        var criador = UUID.nameUUIDFromBytes(("dateca:usuario:" + usuario.getId()).getBytes(StandardCharsets.UTF_8));
        var prova = new Prova(form, criador, true);
        prova.registrarMontagem(usuario.getId(), pedido.embaralharAlternativas());
        for (Item item : pedido.questoes()) {
            int ordem = prova.getQuestoes().size();
            ProvaQuestao copia;
            if (item.origem() == Origem.PROVA) {
                var q = deProvas.get(UUID.fromString(item.id()));
                if (q == null || (!admin && !usuario.getId().equals(q.getProva().getUsuarioImportadorId()))) {
                    throw new ProvaAccessDeniedException();
                }
                var dados = correcoes.paraCopia(q);
                copia = new ProvaQuestao(prova, new ProvaQuestaoForm(dados.texto(), q.getAlternativeA(),
                        q.getAlternativeB(), q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE(),
                        dados.correta(), q.getComment()), ordem);
                copia.vincularOrigem(q.getOrigem());
                copia.getImagens().addAll(q.getImagens());
            } else {
                var q = soltas.get(Long.valueOf(item.id()));
                if (q == null) throw new ProvaInvalidaException("Questão avulsa indisponível.");
                copia = new ProvaQuestao(prova, new ProvaQuestaoForm(q.getStatement(), q.getAlternativeA(),
                        q.getAlternativeB(), q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE(),
                        q.getCorrectAnswer(), null), ordem);
                if (q.getImages() != null) q.getImages().forEach(i -> copia.getImagens().add(i.getImagem()));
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
            taxonomia.copiar(pedido.questoes().get(n).id(),prova.getQuestoes().get(n).getId());
        }
        return prova;
    }
}
