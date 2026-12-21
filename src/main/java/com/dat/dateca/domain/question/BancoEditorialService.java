package com.dat.dateca.domain.question;

import com.dat.dateca.domain.student.StudentRepository;
import com.dat.dateca.domain.user.RoleEnum;
import com.dat.dateca.domain.user.User;
import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import com.dat.dateca.questoes.contracts.QuestoesDeProva;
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
    private final QuestoesDeProva deProvas;
    private final QuestionMultipleChoiceRepository avulsas;
    private final StudentRepository alunos;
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

    private static Map<String, Object> escopo(User user) {
        return escopo(new ContaAutenticada(user.getId(), Papel.valueOf(user.getRoles().name())));
    }

    private static Map<String, Object> escopo(ContaAutenticada conta) {
        if (conta.papel() != Papel.ADMIN && conta.papel() != Papel.PROFESSOR)
            throw new AccessDeniedException("Acesso restrito ao painel");
        return new HashMap<>(Map.of("admin", conta.papel() == Papel.ADMIN, "usuario", conta.contaId()));
    }

    private void autorizar(User user, Collection<String> ids) {
        autorizar(escopo(user), ids);
    }

    /** Recusa o pedido se alguma questão estiver fora do banco visível à conta. */
    public void autorizar(ContaAutenticada conta, Collection<String> ids) {
        autorizar(escopo(conta), ids);
    }

    private void autorizar(Map<String, Object> params, Collection<String> ids) {
        params.put("ids", ids);
        var total = jdbc.queryForObject(QuestaoBancoService.BASE + "select count(*) from banco where id in (:ids)", params, Long.class);
        if (total == null || total != ids.size()) throw new AccessDeniedException("Questão fora do seu banco.");
    }

    public void salvar(User user, List<String> ids, Ficha f, boolean lote) {
        autorizar(user, ids);
        if (!lote && ids.size() != 1) throw new QuestaoInvalidaException("Edite uma resolução de cada vez.");
        if (!f.especialidade().isBlank() && f.disciplina().isBlank())
            throw new QuestaoInvalidaException("Informe a disciplina da especialidade.");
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
            throw new QuestaoInvalidaException("Motivo inválido.");
        var aluno = alunos.findByUserLogin(user.getLogin());
        if (aluno == null) throw new AccessDeniedException("Aluno não encontrado.");
        if (id.matches("[1-9][0-9]{0,17}")) {
            if (!avulsas.existsById(Long.valueOf(id))) throw new EntityNotFoundException();
        } else {
            UUID chave = uuid(id);
            var agora = LocalDateTime.now();
            if (deProvas.abertaAoQuiz(chave, agora).isEmpty()
                    && !deProvas.respondidaPor(chave, aluno.getId()).orElseThrow(EntityNotFoundException::new))
                throw new AccessDeniedException("Prova indisponível.");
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
            throw new QuestaoInvalidaException("Estado inválido.");
        if (jdbc.queryForObject("select count(*) from questao_revisao where id=:id and length(questao)=36",
                Map.of("id",id),Integer.class)>0)
            throw new QuestaoInvalidaException("Simule a decisão antes de publicar.");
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
        throw new QuestaoInvalidaException("Identificador inválido.");
    }
}
