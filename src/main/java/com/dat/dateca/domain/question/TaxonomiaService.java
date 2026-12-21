package com.dat.dateca.domain.question;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.identidade.contracts.Papel;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class TaxonomiaService {
    private final JdbcTemplate db;
    private final EntityManager em;

    public enum Nivel { DISCIPLINA, ESPECIALIDADE, ASSUNTO }
    public record Termo(long id, String nivel, String nome, List<String> nomes) {}
    public record Cadastro(@NotNull Nivel nivel, @NotBlank @Size(max=100) String nome) {}
    public record Mescla(long origem, long destino, long versao, int fichas, int respostas) {}
    public record Catalogo(long versao, Collection<Termo> termos) {}

    private void admin(ContaAutenticada usuario) {
        if (usuario.papel()!=Papel.ADMIN) throw new QuestaoAcessoNegadoException();
    }

    public long avancar() {
        db.update("update tax_versao set versao=versao+1 where id=1");
        return versao();
    }

    private long versao() {
        return db.queryForObject("select versao from tax_versao where id=1",Long.class);
    }

    @Transactional(readOnly=true)
    public Catalogo catalogo(ContaAutenticada usuario) {
        admin(usuario);
        Map<Long,Termo> termos=new LinkedHashMap<>();
        db.query("""
                select t.id,t.nivel,t.nome,n.nome from tax_termo t join tax_nome n on n.termo_id=t.id
                where t.destino is null order by t.nivel,t.nome,n.nome
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            long id=rs.getLong(1);
            if (!termos.containsKey(id)) termos.put(id,new Termo(id,rs.getString(2),rs.getString(3),new ArrayList<>()));
            termos.get(id).nomes().add(rs.getString(4));
        });
        return new Catalogo(versao(),termos.values());
    }

    public void criar(ContaAutenticada usuario,Cadastro c) {
        admin(usuario);
        avancar();
        registrar(c.nivel(),c.nome());
    }

    public String registrar(Nivel nivel,String valor) {
        String nome=valor.strip();
        if (nome.isEmpty()) return "";
        if (db.queryForList("select termo_id from tax_nome where nivel=? and nome=? for update",
                Long.class,nivel.name(),nome).isEmpty()) {
            db.update("insert into tax_termo(nivel,nome) values (?,?)",nivel.name(),nome);
            db.update("insert into tax_nome select nivel,nome,id from tax_termo where nivel=? and nome=?",nivel.name(),nome);
        }
        return nome;
    }

    public void nome(ContaAutenticada usuario,long id,String valor,boolean principal) {
        admin(usuario);
        avancar();
        String nome=valor.strip();
        var nivel=nivel(id);
        var antigo=db.queryForList("select termo_id from tax_nome where nivel=? and nome=?",Long.class,nivel,nome);
        if (antigo.isEmpty()) db.update("insert into tax_nome values (?,?,?)",nivel,nome,id);
        else if (antigo.getFirst()!=id) throw new QuestaoConflitoException("Nome já associado a outro termo. Confira a mesclagem.");
        if (principal) db.update("update tax_termo set nome=? where id=?",nome,id);
    }

    private String nivel(long id) {
        return db.queryForList("select nivel from tax_termo where id=? and destino is null",String.class,id)
                .stream().findFirst().orElseThrow(()->new QuestaoInvalidaException("Termo indisponível."));
    }

    public Mescla simular(ContaAutenticada usuario,long origem,long destino) {
        admin(usuario);
        String nivel=nivel(origem);
        if (origem==destino || !nivel.equals(nivel(destino)))
            throw new QuestaoInvalidaException("Selecione dois termos distintos do mesmo nível.");
        String campo=Nivel.valueOf(nivel).name().toLowerCase(Locale.ROOT)+"_id";
        int fichas=db.queryForObject("select count(*) from tax_ficha where "+campo+"=?",Integer.class,origem);
        int respostas=db.queryForObject("select count(*) from desempenho_questao d join tax_questao q on q.id=d.prova_questao_id where q."+campo+"=?",Integer.class,origem);
        return new Mescla(origem,destino,versao(),fichas,respostas);
    }

    public void mesclar(ContaAutenticada usuario,Mescla previa) {
        admin(usuario);
        db.queryForObject("select versao from tax_versao where id=1 for update",Long.class);
        if (!simular(usuario,previa.origem(),previa.destino()).equals(previa))
            throw new QuestaoConflitoException("O catálogo ou o impacto mudou. Confira a prévia novamente.");
        db.update("update tax_nome set termo_id=? where termo_id=?",previa.destino(),previa.origem());
        db.update("update tax_termo set destino=? where id=? or destino=?",previa.destino(),previa.origem(),previa.origem());
        avancar();
    }

    @Transactional(readOnly=true)
    public Map<UUID,ClassificacaoAtual> atuais(Collection<UUID> ids) {
        if (ids.isEmpty()) return Map.of();
        return em.createQuery("from ClassificacaoAtual where id in :ids",ClassificacaoAtual.class)
                .setParameter("ids",ids).getResultStream().collect(Collectors.toMap(ClassificacaoAtual::getId,Function.identity()));
    }

    public void copiar(String origem,UUID destino) {
        db.update("""
                insert into banco_editorial(questao,disciplina,especialidade,assunto)
                select ?,disciplina,especialidade,assunto from banco_editorial where questao=?
                """,destino.toString(),origem);
    }
}
