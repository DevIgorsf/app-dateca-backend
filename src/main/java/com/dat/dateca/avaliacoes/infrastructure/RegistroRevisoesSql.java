package com.dat.dateca.avaliacoes.infrastructure;

import com.dat.dateca.academico.contracts.PerfisDeAlunos;
import com.dat.dateca.avaliacoes.application.RegistroRevisoes;
import com.dat.dateca.avaliacoes.application.RevisaoAplicacao.DecisaoDocente;
import com.dat.dateca.avaliacoes.application.RevisaoAplicacao.Historico;
import com.dat.dateca.avaliacoes.application.RevisaoAplicacao.Tipo;
import com.dat.dateca.domain.prova.ProvaSubmissao;
import com.dat.dateca.domain.prova.ProvaSubmissaoRepository;
import com.dat.dateca.questoes.contracts.RelatosDeQuestao;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Decisões publicadas e notas alteradas. O relato original pertence a Questões e é lido e concluído pelo contrato.
 */
@Component
@RequiredArgsConstructor
class RegistroRevisoesSql implements RegistroRevisoes {
    private final JdbcTemplate db;
    private final RelatosDeQuestao relatos;
    private final PerfisDeAlunos alunos;
    private final ProvaSubmissaoRepository submissoes;
    private final Clock clock;

    @Override
    public Optional<UUID> provaDoRelato(long relato) {
        return relatos.relato(relato).map(RelatosDeQuestao.Relato::questao).filter(q -> q.length()==36)
                .flatMap(q -> db.queryForList("select bin_to_uuid(prova_id) from prova_questao where id=uuid_to_bin(?)",
                        String.class,q).stream().findFirst().map(UUID::fromString));
    }

    @Override
    public Relato travar(long relato, UUID prova) {
        var r=relatos.travar(relato);
        var turma=db.queryForList("""
                select t.nome from turma_aplicacao a join turma t on t.id=a.turma_id where a.prova_id=uuid_to_bin(?)
                """,String.class,prova.toString()).stream().findFirst().orElse(null);
        return new Relato(UUID.fromString(r.questao()),r.rodada(),r.estado(),turma);
    }

    @Override
    public long ultimaRevisao(UUID prova) {
        return db.queryForObject("select coalesce(max(id),0) from revisao_publicada where prova_id=uuid_to_bin(?)",
                Long.class,prova.toString());
    }

    @Override
    public boolean publicada(long relato, int rodada) {
        return !revisoes(relato,rodada).isEmpty();
    }

    private List<Long> revisoes(long relato, int rodada) {
        return db.queryForList("select id from revisao_publicada where relato_id=? and rodada=?",Long.class,relato,rodada);
    }

    @Override
    public long publicar(Decisao d) {
        var previa=d.previa();
        var p=previa.proposta();
        var r=relatos.travar(d.relato());
        db.update("""
                insert into revisao_publicada(relato_id,rodada,questao,prova_id,titulo,versao,turma,autor_id,
                aprovador_id,descricao,parecer,comunicado,tipo,anterior,alternativa,enunciado,entregas,aumentos,reducoes)
                values (?,?,?,uuid_to_bin(?),?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,r.id(),r.rodada(),r.questao(),d.prova().toString(),d.titulo(),previa.versao(),previa.turma(),
                r.autor(),d.aprovador(),r.descricao(),
                p.parecer(),p.comunicado(),p.tipo().name(),letra(d.anterior()),letra(p.alternativa()),
                p.tipo()==Tipo.TEXTO?p.enunciado():null,previa.entregas(),previa.aumentos(),previa.reducoes());
        relatos.concluir(d.relato(),p.tipo()==Tipo.DESCARTAR,p.parecer());
        return revisoes(d.relato(),previa.rodada()).getFirst();
    }

    private static String letra(Character c) { return c==null?null:c.toString(); }

    @Override
    public void registrarNota(long revisao, UUID submissao, UUID aluno, int antes, int depois) {
        db.update("insert into revisao_nota values (?,uuid_to_bin(?),uuid_to_bin(?),?,?)",
                revisao,submissao.toString(),aluno.toString(),antes,depois);
    }

    @Override
    public Optional<UUID> alunoDoRelato(long relato) {
        return relatos.relato(relato).flatMap(r -> alunos.alunoVinculado(r.autor()));
    }

    @Override
    public List<ProvaSubmissao> entregas(UUID prova) {
        return submissoes.findWithRespostasByProva_Id(prova);
    }

    @Override
    public List<DecisaoDocente> decisoes(boolean todas, long conta) {
        return db.query("""
                select r.*,q.ordem+1 numero from revisao_publicada r
                join prova p on p.id=r.prova_id join prova_questao q on q.id=uuid_to_bin(r.questao)
                where ? or p.usuario_importador_id=? order by r.id desc
                """,(rs,i)->new DecisaoDocente(rs.getLong("id"),rs.getLong("relato_id"),rs.getString("titulo"),
                rs.getInt("versao"),rs.getInt("numero"),rs.getString("turma"),rs.getString("tipo"),
                rs.getString("parecer"),rs.getString("comunicado"),rs.getInt("entregas"),rs.getInt("aumentos"),
                rs.getInt("reducoes"),rs.getLong("aprovador_id"),rs.getObject("publicada_em",LocalDateTime.class)),
                todas,conta);
    }

    @Override
    public List<Historico> doAluno(UUID aluno, long conta) {
        return db.query("""
                select r.*,q.ordem+1 numero,n.antes,n.depois,p.gabarito_ao_final,p.data_encerramento
                from revisao_publicada r join prova p on p.id=r.prova_id
                join prova_questao q on q.id=uuid_to_bin(r.questao)
                left join revisao_nota n on n.revisao_id=r.id and n.aluno_id=uuid_to_bin(?)
                where r.autor_id=? or n.aluno_id is not null order by r.id desc
                """,(rs,i)-> {
            var fim=rs.getObject("data_encerramento",java.time.LocalDate.class);
            boolean livre=!rs.getBoolean("gabarito_ao_final") || fim!=null && fim.isBefore(java.time.LocalDate.now(clock));
            return new Historico(rs.getLong("id"),rs.getLong("relato_id"),rs.getString("titulo"),rs.getInt("versao"),
                    rs.getInt("numero"),rs.getString("turma"),livre?rs.getString("tipo"):null,
                    livre?rs.getString("comunicado"):"Decisão disponível após a liberação do gabarito.",
                    livre?rs.getObject("antes",Integer.class):null,livre?rs.getObject("depois",Integer.class):null,
                    rs.getObject("publicada_em",LocalDateTime.class));
        },aluno.toString(),conta);
    }
}
