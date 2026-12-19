package com.dat.dateca.domain.question;

import com.dat.dateca.domain.prova.*;
import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.importacao.application.dto.ExamDraftReviewView;
import com.dat.dateca.importacao.domain.*;
import com.dat.dateca.importacao.infrastructure.persistence.ImportJobRepository;
import com.dat.dateca.shared.storage.FileStoragePort;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class BancoEditorialService {
    private final NamedParameterJdbcTemplate jdbc;
    private final ProvaQuestaoRepository provas;
    private final QuestionMultipleChoiceRepository avulsas;
    private final StudentRepository alunos;
    private final ProvaSubmissaoRepository submissoes;
    private final ImportJobRepository jobs;
    private final ProvaRepository atividades;
    private final FileStoragePort arquivos;
    private final CorrecaoBanco correcoes;
    private final TaxonomiaService taxonomia;

    public record Ficha(@NotNull @Size(max=100) String disciplina, @NotNull @Size(max=100) String especialidade,
                        @NotNull @Size(max=100) String assunto, @Size(max=10000) String resolucao,
                        @Size(max=3000) String referencia) {}
    public record Relato(@NotBlank String motivo, @NotBlank @Size(max=1200) String descricao) {}
    public record Decisao(@NotBlank String estado, @NotBlank @Size(max=1200) String parecer) {}
    public record Registro(long id, String questao, String titulo, String enunciado, String provaId,
                           String motivo, String descricao, String estado, String parecer, LocalDateTime criadaEm, Integer versao,
                           String turma, String alternativa, List<String> opcoes, String comunicado, String tipo,
                           Integer entregas, Integer aumentos, Integer reducoes, LocalDateTime publicadaEm, Long aprovador) {}
    public record Candidato(String id, String titulo, String provaId, int numero, String enunciado, int percentual) {}

    private Map<String, Object> escopo(User user) {
        if (user.getRoles() != RoleEnum.ADMIN && user.getRoles() != RoleEnum.PROFESSOR)
            throw new AccessDeniedException("Acesso restrito ao painel");
        return new HashMap<>(Map.of("admin", user.getRoles() == RoleEnum.ADMIN, "usuario", user.getId()));
    }

    private void autorizar(User user, Collection<String> ids) {
        var params = escopo(user);
        params.put("ids", ids);
        var total = jdbc.queryForObject(QuestaoBancoService.BASE + "select count(*) from banco where id in (:ids)", params, Long.class);
        if (total == null || total != ids.size()) throw new AccessDeniedException("Questão fora do seu banco.");
    }

    public void salvar(User user, List<String> ids, Ficha f, boolean lote) {
        autorizar(user, ids);
        if (!lote && ids.size() != 1) throw new ProvaInvalidaException("Edite uma resolução de cada vez.");
        if (!f.especialidade().isBlank() && f.disciplina().isBlank())
            throw new ProvaInvalidaException("Informe a disciplina da especialidade.");
        taxonomia.avancar();
        String disciplina=taxonomia.registrar(TaxonomiaService.Nivel.DISCIPLINA,f.disciplina());
        String especialidade=taxonomia.registrar(TaxonomiaService.Nivel.ESPECIALIDADE,f.especialidade());
        String assunto=taxonomia.registrar(TaxonomiaService.Nivel.ASSUNTO,f.assunto());
        for (String id : ids) {
            if (user.getRoles() != RoleEnum.ADMIN && id.matches("[0-9]+")) {
                var professor = avulsas.findById(Long.valueOf(id)).orElseThrow().getProfessorCreate();
                if (professor == null || !user.getId().equals(professor.getUsuarioId()))
                    throw new AccessDeniedException("A questão avulsa pertence a outro professor.");
            }
            var params = new HashMap<String,Object>();
            params.put("id", id);
            params.put("d", disciplina);
            params.put("e", especialidade);
            params.put("a", assunto);
            params.put("r", lote ? null : f.resolucao());
            params.put("b", lote ? null : f.referencia());
            jdbc.update("""
                insert into banco_editorial(questao, disciplina, especialidade, assunto, resolucao, referencia)
                values (:id,:d,:e,:a,:r,:b)
                on duplicate key update disciplina=:d, especialidade=:e, assunto=:a
                """ + (lote ? "" : ", resolucao=:r, referencia=:b"), params);
        }
    }

    @Transactional(readOnly=true)
    public Map<String,String> comentarios(List<String> ids) {
        Map<String,String> textos = new HashMap<>();
        if (!ids.isEmpty()) jdbc.query("select questao,resolucao,referencia from banco_editorial where questao in (:ids)",
                Map.of("ids", ids), rs -> {
                    String texto = Objects.toString(rs.getString(2), "").strip();
                    String ref = Objects.toString(rs.getString(3), "").strip();
                    if (!ref.isEmpty()) texto += (texto.isEmpty() ? "" : "\n\n") + "Referência: " + ref;
                    if (!texto.isEmpty()) textos.put(rs.getString(1), texto);
                });
        return textos;
    }

    public void relatar(User user, String id, Relato relato) {
        if (user.getRoles() != RoleEnum.STUDENT) throw new AccessDeniedException("Apenas alunos.");
        if (!List.of("Gabarito","Enunciado","Alternativas","Imagem","Outro").contains(relato.motivo()))
            throw new ProvaInvalidaException("Motivo inválido.");
        var aluno = alunos.findByUserLogin(user.getLogin());
        if (aluno == null) throw new AccessDeniedException("Aluno não encontrado.");
        if (id.matches("[1-9][0-9]{0,17}")) {
            if (!avulsas.existsById(Long.valueOf(id))) throw new EntityNotFoundException();
        } else {
            UUID chave = uuid(id);
            var agora = LocalDateTime.now();
            if (provas.buscarParaQuiz(chave, agora.toLocalDate(), agora.toLocalTime()).isEmpty()) {
                var q = provas.findById(chave).orElseThrow(EntityNotFoundException::new);
                if (!submissoes.existsByProva_IdAndStudentId(q.getProva().getId(), aluno.getId()))
                    throw new AccessDeniedException("Prova indisponível.");
            }
        }
        jdbc.update("""
            insert into questao_revisao(questao,usuario_id,motivo,descricao) values (:id,:user,:tipo,:texto)
            on duplicate key update rodada=rodada+1, motivo=:tipo, descricao=:texto, estado='ABERTA', parecer=null
            """, Map.of("id",id,"user",user.getId(),"tipo",relato.motivo(),"texto",relato.descricao().strip()));
    }


    public List<Registro> fila(User user, String estado) {
        var params = escopo(user);
        params.put("estado", estado);
        return jdbc.query(QuestaoBancoService.BASE + """
            select r.id,r.questao,b.titulo,b.enunciado,b.prova,r.motivo,r.descricao,r.estado,r.parecer,r.criada_em,
                   p.versao,t.nome,q.correct_answer,q.alternativea,q.alternativeb,q.alternativec,q.alternatived,q.alternativee,
                   h.comunicado,h.tipo,h.entregas,h.aumentos,h.reducoes,h.publicada_em,h.aprovador_id
            from questao_revisao r join banco b on b.id=r.questao
            left join prova_questao q on bin_to_uuid(q.id)=r.questao
            left join prova p on p.id=q.prova_id
            left join turma_aplicacao a on a.prova_id=p.id left join turma t on t.id=a.turma_id
            left join revisao_publicada h on h.relato_id=r.id and h.rodada=r.rodada
            where r.estado=:estado order by r.criada_em,r.id limit 200
            """, params, (rs,n) -> new Registro(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getTimestamp(10).toLocalDateTime(),
                rs.getObject(11,Integer.class),rs.getString(12),rs.getString(13),
                Arrays.asList(rs.getString(14),rs.getString(15),rs.getString(16),rs.getString(17),rs.getString(18)),
                rs.getString(19),rs.getString(20),rs.getObject(21,Integer.class),rs.getObject(22,Integer.class),
                rs.getObject(23,Integer.class),rs.getObject(24,LocalDateTime.class),rs.getObject(25,Long.class)));
    }

    public void decidir(User user, long id, Decisao d) {
        if (user.getRoles() != RoleEnum.ADMIN) throw new AccessDeniedException("Somente administradores podem concluir a revisão.");
        if (!List.of("EM_ANALISE","RESOLVIDA","DESCARTADA","ABERTA").contains(d.estado()))
            throw new ProvaInvalidaException("Estado inválido.");
        if (jdbc.queryForObject("select count(*) from questao_revisao where id=:id and length(questao)=36",
                Map.of("id",id),Integer.class)>0)
            throw new ProvaInvalidaException("Simule a decisão antes de publicar.");
        if (jdbc.update("update questao_revisao set estado=:e, parecer=:p where id=:id",
                Map.of("e",d.estado(),"p",d.parecer().strip(),"id",id)) == 0) throw new EntityNotFoundException();
    }

    public List<Candidato> semelhantes(User user, String texto, String ignorar) {
        var params = escopo(user);
        var alvo = Semelhanca.de(texto);
        var melhores = new PriorityQueue<Candidato>(Comparator.comparingInt(Candidato::percentual));
        jdbc.query(QuestaoBancoService.BASE + "select id,titulo,prova,numero,enunciado from banco where enunciado is not null",
                params, rs -> {
                    if (ignorar.equals(rs.getString(1)) || ignorar.equals(rs.getString(3))) return;
                    int valor = alvo.pontuar(Semelhanca.de(rs.getString(5)));
                    if (valor < 65) return;
                    melhores.add(new Candidato(rs.getString(1),rs.getString(2),rs.getString(3),rs.getInt(4),rs.getString(5),valor));
                    if (melhores.size() > 20) melhores.poll();
                });
        return melhores.stream().sorted(Comparator.comparingInt(Candidato::percentual).reversed()).toList();
    }

    private UUID uuid(String valor) {
        try {
            var id = UUID.fromString(valor);
            if (id.toString().equals(valor)) return id;
        } catch (IllegalArgumentException ignored) { }
        throw new ProvaInvalidaException("Identificador inválido.");
    }

    public ExamDraftReviewView copiar(User user, String id, UUID jobId, UUID provaId) {
        autorizar(user, List.of(id));
        if (provaId != null) {
            if (user.getRoles() != RoleEnum.ADMIN) throw new AccessDeniedException("Edição restrita.");
            var prova = atividades.findLockedById(provaId).orElseThrow(EntityNotFoundException::new);
            if (!prova.importadaComOrigem() || prova.getProximaVersaoId() != null ||
                    !jobId.equals(prova.getQuestoes().getFirst().getOrigem().getExam().getSourceImportJobId()))
                throw new ProvaConflitoException("Abra a versão atual da prova.");
        }
        var job = jobs.findById(jobId).orElseThrow(EntityNotFoundException::new);
        if (provaId == null && (!job.isReadyForReview() || !user.getId().equals(job.getCreatedByUserId())))
            throw new AccessDeniedException("Rascunho indisponível.");
        var draft = job.getExamDraft();
        var lista = draft.getQuestions();
        int numero = lista.stream().map(QuestionDraft::getNumber).filter(Objects::nonNull).max(Integer::compare).orElse(0) + 1;
        QuestionDraft nova;
        if (id.matches("[0-9]+")) {
            var q = avulsas.findById(Long.valueOf(id)).orElseThrow(EntityNotFoundException::new);
            nova = criar(numero, lista.size(), q.getStatement(), q.getCorrectAnswer(), q.getAlternativeA(),
                    q.getAlternativeB(), q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE());
            for (var img : q.getImages()) anexar(nova, img.getImagem());
        } else {
            var q = provas.findById(uuid(id)).orElseThrow(EntityNotFoundException::new);
            var dados = correcoes.paraCopia(q);
            if (q.getOrigem() != null) {
                var original = q.getOrigem();
                String texto = dados.texto();
                var base = original.getSharedText();
                if (base != null && texto.startsWith(base.text() + "\n\n")) {
                    texto = texto.substring(base.text().length() + 2);
                }
                nova = new QuestionDraft(numero, texto, false, dados.correta(), null, true, lista.size());
                if (base != null) nova.setSharedText(new com.dat.dateca.shared.SharedText(UUID.randomUUID(), base.text()));
                for (var opcao : original.getAlternatives()) {
                    nova.addAlternative(new AlternativeDraft(opcao.getLabel(), opcao.getAlternativeText(),
                            nova.getAlternatives().size()));
                }
                nova.setTopic(original.getTopic());
                for (var img : q.getOrigem().getImages()) {
                    var copia = new QuestionImageDraft(img.getStorageKey(),img.getContentType(),img.getOrdem());
                    copia.setAlternativeLabel(img.getAlternativeLabel());
                    nova.addImage(copia);
                }
            } else {
                nova = criar(numero, lista.size(), dados.texto(), dados.correta(), q.getAlternativeA(),
                        q.getAlternativeB(), q.getAlternativeC(), q.getAlternativeD(), q.getAlternativeE());
                for (var img : q.getImagens()) anexar(nova,img);
            }
        }
        var temas = jdbc.queryForList("select assunto from tax_ficha where questao=:id and assunto<>''",
                Map.of("id",id),String.class);
        if (!temas.isEmpty()) nova.setTopic(temas.getFirst());
        draft.addQuestion(nova);
        return ExamDraftReviewView.from(jobs.saveAndFlush(job));
    }

    private QuestionDraft criar(int numero, int ordem, String texto, Character correta, String... opcoes) {
        var q = new QuestionDraft(numero,texto,false,correta,null,true,ordem);
        for (int i=0; i<opcoes.length; i++) {
            if (opcoes[i] != null && !opcoes[i].isBlank()) q.addAlternative(new AlternativeDraft((char)('A'+i),opcoes[i],i));
        }
        return q;
    }

    private void anexar(QuestionDraft q, byte[] imagem) {
        boolean png = imagem.length >= 4 && imagem[0] == (byte) 0x89 && imagem[1] == 'P'
                && imagem[2] == 'N' && imagem[3] == 'G';
        String chave = arquivos.store(imagem, png ? "banco.png" : "banco.jpg");
        q.addImage(new QuestionImageDraft(chave, png ? "image/png" : "image/jpeg", q.getImages().size()));
    }
}
