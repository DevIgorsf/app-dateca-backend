package com.dat.dateca.avaliacoes.application;

import com.dat.dateca.academico.contracts.Turmas;
import com.dat.dateca.domain.prova.Prova;
import com.dat.dateca.domain.prova.ProvaAccessDeniedException;
import com.dat.dateca.domain.prova.ProvaConflitoException;
import com.dat.dateca.domain.prova.ProvaNaoEncontradaException;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * As provas do professor no painel: só as que ele montou ou importou. A lista de todas as provas continua exclusiva
 * da administração.
 */
@Service
@RequiredArgsConstructor
public class ProvasDoProfessor {
    private final RegistroProvasDoProfessor registro;
    private final Turmas turmas;
    private final Clock clock;

    public enum Tipo { MONTADA, IMPORTADA }

    public record TurmaDaProva(UUID id, String nome) {
    }

    public record Item(UUID id, String titulo, Tipo tipo, int versao, UUID versaoAnteriorId, UUID proximaVersaoId,
                       String situacao, String visibilidade, TurmaDaProva turma, LocalDate abertura,
                       LocalDate encerramento, LocalDateTime criadaEm, int questoes, long entregas, long emAndamento,
                       long relatosAbertos) {
    }

    /** Questão da prova montada, no formato do banco, para o montador reaproveitar. */
    public record QuestaoDaComposicao(String id, String origem, int numero, UUID provaId, String tituloProva,
                                      String enunciado, String materia) {
    }

    /** O que o montador precisa para duplicar a prova. Datas e destinatários ficam para a nova aplicação. */
    public record Composicao(String titulo, String disciplina, String dificuldade, Integer duracaoMinutos,
                             boolean embaralharAlternativas, boolean gabaritoAoFinal,
                             List<QuestaoDaComposicao> questoes) {
    }

    @Transactional(readOnly = true)
    public List<Item> listar(ContaAutenticada conta) {
        if (conta.papel() != Papel.PROFESSOR) throw new ProvaAccessDeniedException();
        var provas = registro.doAutor(conta.contaId());
        var numeros = registro.numeros(conta.contaId());
        var aplicadas = numeros.values().stream().map(RegistroProvasDoProfessor.Numeros::turma)
                .filter(Objects::nonNull).distinct().toList();
        Map<UUID, String> nomes = aplicadas.isEmpty() ? Map.of() : turmas.nomes(aplicadas);
        return provas.stream().map(p -> {
            var n = numeros.getOrDefault(p.getId(), new RegistroProvasDoProfessor.Numeros(0, 0, 0, 0, null));
            var turma = n.turma() == null ? null : new TurmaDaProva(n.turma(), nomes.get(n.turma()));
            return new Item(p.getId(), p.getTitulo(), p.isImportada() ? Tipo.IMPORTADA : Tipo.MONTADA, p.getVersao(),
                    p.getVersaoAnteriorId(), p.getProximaVersaoId(), p.getStatusCalculado(clock),
                    p.getVisibilidade().name(), turma, p.getDataAbertura(), p.getDataEncerramento(), p.getCriadaEm(),
                    n.questoes(), n.entregas(), n.emAndamento(), n.relatosAbertos());
        }).toList();
    }

    /**
     * Composição de uma prova montada pelo professor, para duplicar e revisar antes de publicar. Cada questão aponta
     * para a cópia gravada na prova, que continua no banco do autor.
     */
    @Transactional(readOnly = true)
    public Composicao composicao(ContaAutenticada conta, UUID id) {
        if (conta.papel() != Papel.PROFESSOR) throw new ProvaAccessDeniedException();
        Prova prova = registro.prova(id).orElseThrow(() -> new ProvaNaoEncontradaException("Prova não encontrada"));
        if (!Long.valueOf(conta.contaId()).equals(prova.getUsuarioImportadorId())) throw new ProvaAccessDeniedException();
        if (prova.isImportada()) {
            throw new ProvaConflitoException("Provas importadas não são duplicadas: edite a prova para publicar uma nova versão.");
        }
        var questoes = prova.getQuestoes().stream().map(q -> new QuestaoDaComposicao(q.getId().toString(), "PROVA",
                q.getOrdem() + 1, prova.getId(), prova.getTitulo(), q.getStatement(), prova.getDisciplina())).toList();
        return new Composicao(prova.getTitulo(), prova.getDisciplina(), prova.getDificuldade().getDescription(),
                prova.getDuracaoMinutos(),
                Boolean.TRUE.equals(prova.getEmbaralharAlternativas()), prova.isGabaritoAoFinal(), questoes);
    }
}
