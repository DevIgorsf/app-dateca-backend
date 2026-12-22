package com.dat.dateca.instituicoes.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Vagas e segmentos contratados por uma instituição em um período. {@code inicio} e {@code fim} são dias no fuso dos
 * alunos, os dois inclusivos. Encerrar antes do fim grava {@code encerradoEm}, e o contrato deixa de valer na hora.
 */
public record Contrato(long id, long instituicao, LocalDate inicio, LocalDate fim, int vagasProfessor, int vagasAluno,
                       Set<Long> segmentos, String observacao, Instant encerradoEm, Long encerradoPor, String motivoEncerramento) {
    public enum Situacao { AGENDADO, VIGENTE, ENCERRADO }

    public static final int VAGAS_MAXIMAS = 100_000;
    public static final int DURACAO_MAXIMA_ANOS = 5;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public Contrato {
        if (inicio == null || fim == null || fim.isBefore(inicio))
            throw new ConflitoInstitucional("O último dia do contrato não pode ser anterior ao primeiro.");
        if (fim.isAfter(inicio.plusYears(DURACAO_MAXIMA_ANOS)))
            throw new ConflitoInstitucional("Um contrato dura no máximo " + DURACAO_MAXIMA_ANOS + " anos.");
        if (vagasProfessor < 0 || vagasAluno < 0 || vagasProfessor > VAGAS_MAXIMAS || vagasAluno > VAGAS_MAXIMAS)
            throw new ConflitoInstitucional("As vagas vão de 0 a " + VAGAS_MAXIMAS + ".");
        if (vagasProfessor + vagasAluno == 0) throw new ConflitoInstitucional("Informe ao menos uma vaga de professor ou de aluno.");
        if (segmentos == null || segmentos.isEmpty()) throw new ConflitoInstitucional("Escolha ao menos um segmento do banco.");
        segmentos = Set.copyOf(segmentos);
        observacao = observacao == null ? "" : observacao.strip();
        if (observacao.length() > 300) throw new ConflitoInstitucional("A observação tem até 300 caracteres.");
    }

    public Situacao situacao(LocalDate hoje) {
        if (encerradoEm != null || hoje.isAfter(fim)) return Situacao.ENCERRADO;
        return hoje.isBefore(inicio) ? Situacao.AGENDADO : Situacao.VIGENTE;
    }

    /** Ainda ocupa o período: os encerrados antes do fim liberam os dias restantes. */
    public boolean ocupa(LocalDate de, LocalDate ate) {
        return encerradoEm == null && !inicio.isAfter(ate) && !fim.isBefore(de);
    }

    public Contrato editar(LocalDate inicio, LocalDate fim, int vagasProfessor, int vagasAluno, Set<Long> segmentos, String observacao) {
        return new Contrato(id, instituicao, inicio, fim, vagasProfessor, vagasAluno, segmentos, observacao, null, null, null);
    }

    public Contrato encerrar(Instant agora, long autor, String motivo) {
        return new Contrato(id, instituicao, inicio, fim, vagasProfessor, vagasAluno, segmentos, observacao, agora, autor, motivo);
    }

    public String periodo() {
        return DATA.format(inicio) + " a " + DATA.format(fim);
    }

    public String resumo(Map<Long, String> nomes) {
        String seg = segmentos.stream().map(s -> nomes.getOrDefault(s, "#" + s)).collect(Collectors.toCollection(TreeSet::new))
                .stream().collect(Collectors.joining(", "));
        return periodo() + " · " + vagasProfessor + (vagasProfessor == 1 ? " vaga" : " vagas") + " de professor · "
                + vagasAluno + (vagasAluno == 1 ? " vaga" : " vagas") + " de aluno · Segmentos: " + seg
                + (observacao.isEmpty() ? "" : " · " + observacao);
    }
}
