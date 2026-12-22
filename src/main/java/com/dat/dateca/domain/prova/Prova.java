package com.dat.dateca.domain.prova;

import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.shared.tempo.Fuso;
import com.dat.dateca.questoes.contracts.SegmentosDoBanco;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class Prova {

    public static final int DURACAO_MAXIMA_MINUTOS = 600;

    @Id
    @UuidGenerator
    private UUID id;

    private String titulo;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String descricao;

    private String disciplina;

    @Enumerated(EnumType.STRING)
    private PointsEnum dificuldade;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String capaUrl;

    private LocalDate dataAbertura;

    private LocalTime horaAbertura;

    private LocalDate dataEncerramento;

    private Integer maxParticipantes;

    @Enumerated(EnumType.STRING)
    private VisibilidadeProva visibilidade;

    private boolean publicada;

    @Column(nullable = false)
    private int versao = 1;
    private UUID versaoAnteriorId;
    private UUID proximaVersaoId;

    public void suceder(Prova anterior) {
        if (anterior.proximaVersaoId != null || id == null || anterior.id == null || id.equals(anterior.id)) {
            throw new ProvaConflitoException("A versão publicada mudou. Abra a versão atual.");
        }
        versao = anterior.versao + 1;
        versaoAnteriorId = anterior.id;
        anterior.proximaVersaoId = id;
    }

    public String tituloComVersao() {
        return versao == 1 && proximaVersaoId == null ? titulo : titulo + " · Versão " + versao;
    }

    private Long usuarioImportadorId;

    private Boolean embaralharAlternativas;

    @Column(name = "segmento_id", nullable = false)
    private long segmentoId = SegmentosDoBanco.PADRAO;

    /** Importada pela administração. As questões entram no banco usado por todos. */
    @Column(nullable = false)
    private boolean oficial;

    /** Desafio rápido: as questões foram sorteadas do banco, nem o autor as escolheu. Por isso ele também responde. */
    @Column(nullable = false)
    private boolean sorteada;

    public void marcarSorteada() {
        sorteada = true;
    }

    /** Veio de um arquivo. As provas montadas repetem questões que já estão no banco. */
    public boolean isImportada() {
        return usuarioImportadorId != null && embaralharAlternativas == null;
    }

    /** O segmento em rascunho esconde só o conteúdo oficial. As provas próprias não dependem dele. */
    public boolean ocultaPeloSegmento(java.util.Set<Long> liberados) {
        return oficial && !liberados.contains(segmentoId);
    }

    /** Retirada pela administração. Só o autor continua vendo a prova, com o motivo. */
    private LocalDateTime retiradaEm;
    private String retiradaMotivo;
    private Long retiradaPor;

    public boolean isRetirada() {
        return retiradaEm != null;
    }

    public void retirar(String motivo, long admin, LocalDateTime agora) {
        if (!isDeAluno()) throw new ProvaConflitoException("Só provas criadas por alunos são retiradas por denúncia.");
        if (isRetirada()) throw new ProvaConflitoException("Esta prova já foi retirada.");
        retiradaEm = agora;
        retiradaMotivo = motivo;
        retiradaPor = admin;
    }

    public void restaurar() {
        if (!isRetirada()) throw new ProvaConflitoException("Esta prova não está retirada.");
        retiradaEm = null;
        retiradaMotivo = null;
        retiradaPor = null;
    }

    /** Criada por um aluno no aplicativo. Professores e administração montam ou importam pelo painel. */
    public boolean isDeAluno() {
        return usuarioImportadorId == null && !oficial;
    }

    /** Desafio público: aberto a todos, por isso com as mesmas condições para todos. */
    public boolean isDesafio() {
        return isDeAluno() && visibilidade == VisibilidadeProva.TODOS;
    }

    /**
     * Regras do desafio público: só questões do banco oficial, tempo definido, modo prova e encerramento. Todos
     * recebem as mesmas questões, com uma tentativa, e o gabarito sai no encerramento.
     */
    public void exigirRegrasDoDesafio() {
        if (!isDesafio() || !publicada) return;
        if (questoes.stream().anyMatch(q -> q.getBancoQuestaoId() == null)) {
            throw new ProvaInvalidaException("O desafio público usa só questões do banco. Remova as questões digitadas ou escolha Somente amigos.");
        }
        if (duracaoMinutos == null) throw new ProvaInvalidaException("Defina o tempo para responder o desafio.");
        if (!gabaritoAoFinal || dataEncerramento == null) {
            throw new ProvaInvalidaException("O desafio público precisa do modo prova e de uma data de encerramento.");
        }
    }

    public void tornarOficial() {
        this.oficial = true;
    }

    public void classificar(long segmento) {
        this.segmentoId = segmento;
    }

    public void registrarMontagem(Long professor, boolean embaralhar) {
        registrarImportador(professor);
        this.embaralharAlternativas = embaralhar;
    }

    /** Tempo para responder a partir do início da tentativa. Nulo = sem limite. */
    @Column(name = "duracao_minutos")
    private Integer duracaoMinutos;

    /** Modo prova: gabarito, nota e ranking só depois do encerramento. */
    @Column(name = "gabarito_ao_final", nullable = false)
    private boolean gabaritoAoFinal;

    public void registrarImportador(Long usuarioId) {
        this.usuarioImportadorId = usuarioId;
    }

    public boolean importadaComOrigem() {
        return embaralharAlternativas == null && publicada && usuarioImportadorId != null && !questoes.isEmpty()
                && questoes.stream().allMatch(q -> q.getOrigem() != null);
    }

    @Column(name = "criador_id", nullable = false)
    private UUID criadorId;

    @Column(name = "criada_em", nullable = false)
    private LocalDateTime criadaEm;

    @OneToMany(mappedBy = "prova", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("ordem ASC")
    private List<ProvaQuestao> questoes = new ArrayList<>();

    public Prova(ProvaForm form, UUID criadorId, boolean publicada) {
        this.titulo = form.titulo();
        this.descricao = form.descricao();
        this.disciplina = form.disciplina();
        this.dificuldade = form.dificuldade();
        this.capaUrl = form.capaUrl();
        this.dataAbertura = form.dataAbertura();
        this.horaAbertura = form.horaAbertura();
        this.dataEncerramento = form.dataEncerramento();
        this.maxParticipantes = form.maxParticipantes();
        this.visibilidade = form.visibilidade();
        this.publicada = publicada;
        this.duracaoMinutos = form.duracaoMinutos();
        this.gabaritoAoFinal = Boolean.TRUE.equals(form.gabaritoAoFinal());
        this.criadorId = criadorId;
        this.criadaEm = LocalDateTime.now();
        this.questoes = montarQuestoes(form);
    }

    public void atualizar(ProvaForm form, boolean publicada) {
        this.titulo = form.titulo();
        this.descricao = form.descricao();
        this.disciplina = form.disciplina();
        this.dificuldade = form.dificuldade();
        this.capaUrl = form.capaUrl();
        this.dataAbertura = form.dataAbertura();
        this.horaAbertura = form.horaAbertura();
        this.dataEncerramento = form.dataEncerramento();
        this.maxParticipantes = form.maxParticipantes();
        this.visibilidade = form.visibilidade();
        this.publicada = publicada;
        this.duracaoMinutos = form.duracaoMinutos();
        this.gabaritoAoFinal = Boolean.TRUE.equals(form.gabaritoAoFinal());

        this.questoes.clear();
        this.questoes.addAll(montarQuestoes(form));
    }

    private List<ProvaQuestao> montarQuestoes(ProvaForm form) {
        List<ProvaQuestao> novasQuestoes = new ArrayList<>();
        List<ProvaQuestaoForm> questoesForm = form.questoes() != null ? form.questoes() : List.of();

        int ordem = 0;
        for (ProvaQuestaoForm questaoForm : questoesForm) {
            novasQuestoes.add(new ProvaQuestao(this, questaoForm, ordem++));
        }

        return novasQuestoes;
    }

    public void publicar() {
        this.publicada = true;
    }

    public void definirCapa(String capaUrl) {
        this.capaUrl = capaUrl;
    }

    public String getStatusCalculado() {
        return getStatusCalculado(Clock.system(Fuso.ALUNOS));
    }

    /** Datas e horas da prova são de Brasília, mesmo quando a JVM roda em outro fuso. */
    public String getStatusCalculado(Clock clock) {
        if (!publicada) {
            return "Rascunho";
        }
        if (isRetirada()) {
            return "Retirada";
        }

        LocalDate hoje = LocalDate.now(clock);

        if (dataAbertura != null && (dataAbertura.isAfter(hoje) ||
                (dataAbertura.equals(hoje) && horaAbertura != null && LocalTime.now(clock).isBefore(horaAbertura)))) {
            return "Agendado";
        }

        if (dataEncerramento != null && dataEncerramento.isBefore(hoje)) {
            return "Encerrado";
        }

        return "Ativo";
    }

    /** Primeiro instante em que a prova está encerrada: meia-noite do dia seguinte ao encerramento. */
    public Instant fimDoPeriodo() {
        return dataEncerramento == null ? null
                : dataEncerramento.plusDays(1).atStartOfDay(Fuso.ALUNOS).toInstant();
    }

    public boolean isGabaritoDisponivel(Clock clock) {
        return !gabaritoAoFinal || "Encerrado".equals(getStatusCalculado(clock));
    }

    /** Quando o gabarito do modo prova é liberado, em horário de Brasília. Nulo fora do modo prova. */
    public LocalDateTime getGabaritoLiberadoEm() {
        return gabaritoAoFinal && dataEncerramento != null ? dataEncerramento.plusDays(1).atStartOfDay() : null;
    }

    public boolean isRankingDisponivel() {
        String status = getStatusCalculado();
        if (gabaritoAoFinal) {
            return status.equals("Encerrado");
        }
        return status.equals("Ativo") || status.equals("Encerrado");
    }

    /**
     * Confere se o aluno pode ver a prova. O criador sempre vê. As demais exigem publicação e, conforme a
     * visibilidade, convocação pela turma ou amizade com o criador. As consultas só rodam quando necessárias.
     *
     * @param aluno perfil de aluno do usuário; nulo quando ele não tem perfil de aluno
     */
    public void exigirVisivelPara(UUID aluno, BooleanSupplier convocado, BooleanSupplier amigoDoCriador) {
        if (aluno != null && aluno.equals(getCriadorId())) {
            return;
        }
        if (!isPublicada() || isRetirada()) {
            throw new ProvaAccessDeniedException();
        }
        if (getVisibilidade() == VisibilidadeProva.TURMA && (aluno == null || !convocado.getAsBoolean())) {
            throw new ProvaAccessDeniedException();
        }
        if (getVisibilidade() == VisibilidadeProva.AMIGOS && (aluno == null || !amigoDoCriador.getAsBoolean())) {
            throw new ProvaAccessDeniedException();
        }
    }

    /** Pontos de cada acerto, definidos pela dificuldade da prova. */
    public int pesoPorAcerto() {
        return getDificuldade().getKey();
    }

    /** Dia em que o gabarito poderá ser visto; nulo se já estiver liberado ou não tiver data de liberação. */
    public java.time.LocalDate gabaritoVisivelAPartir(Clock clock) {
        return isGabaritoDisponivel(clock) || getGabaritoLiberadoEm() == null
                ? null : getGabaritoLiberadoEm().toLocalDate();
    }
}
