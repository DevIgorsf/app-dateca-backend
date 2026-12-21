package com.dat.dateca.domain.question;

import com.dat.dateca.identidade.contracts.ContaAutenticada;
import com.dat.dateca.questoes.contracts.OrigemQuestao;
import com.dat.dateca.questoes.contracts.PointsEnum;
import com.dat.dateca.domain.Pagina;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class QuestaoBancoService {
    private final NamedParameterJdbcTemplate jdbc;

    public record Resultado(List<QuestaoBancoDTO> content, long totalElements, int number, int size,
                            long totalQuestoes, List<String> materias) {}

    // O professor encontra o banco oficial e as próprias questões, e só altera as próprias.
    // Aplica o escopo do usuário antes de combinar as duas origens, inclusive para os filtros e totais.
    static final String BASE = """
            with banco as (
              select bin_to_uuid(q.id) id, 'PROVA' origem, q.ordem + 1 numero,
                     bin_to_uuid(p.id) prova, p.titulo, q.statement enunciado,
                     coalesce(nullif(f.disciplina,''), p.disciplina) materia, p.dificuldade declarada, p.criada_em criada,
                     (:admin or coalesce(p.usuario_importador_id = :usuario, false)) editavel, p.oficial
              from prova_questao q join prova p on p.id = q.prova_id
              left join tax_ficha f on f.questao = bin_to_uuid(q.id)
              where :admin or p.usuario_importador_id = :usuario
                 or (p.oficial and p.proxima_versao_id is null
                     and exists (select 1 from segmento s where s.id = p.segmento_id and s.situacao <> 'RASCUNHO'))
              union all
              select cast(q.id as char), 'AVULSA', q.id, null, null, q.statement, coalesce(nullif(f.disciplina,''), c.name), q.points_enum, null,
                     true, false
              from question q join question_multiple_choice m on m.id = q.id join course c on c.id = q.course_id
              left join professors autor on autor.id = q.professor_create_id
              left join tax_ficha f on f.questao = cast(q.id as char)
              where :admin or autor.usuario_id = :usuario
            )
            """;

    private static final String FILTRADAS = BASE + """
            , historico as (
              select bin_to_uuid(prova_questao_id) id, 'PROVA' origem, count(*) respostas, sum(acertou) acertos
              from desempenho_questao where fonte <> 'REVISAO' group by prova_questao_id
              union all
              select cast(question_id as char), 'AVULSA', count(*), sum(correct)
              from question_answer_result where question_id is not null group by question_id
            ), taxas as (
              select b.*, coalesce(f.disciplina,'') disciplina, coalesce(f.especialidade,'') especialidade,
                     coalesce(f.assunto,'') assunto, f.resolucao, f.referencia,
                     (select count(*) from questao_revisao r where r.questao=b.id and r.estado in ('ABERTA','EM_ANALISE')) pendencias,
                     h.respostas, h.acertos, round(cast(h.acertos as decimal(30,12)) / h.respostas, 3) taxa
              from banco b left join historico h on b.origem = h.origem and b.id = h.id
              left join tax_ficha f on f.questao=b.id
              where (:origem = '' or b.origem = :origem) and (:materia = '' or b.materia = :materia)
                and (:acervo = '' or b.oficial = (:acervo = 'OFICIAL'))
                and (:busca = '' or convert(b.enunciado using utf8mb4) collate utf8mb4_0900_ai_ci like :padrao escape '!'
                     or convert(concat_ws(' ',f.disciplina,f.especialidade,f.assunto) using utf8mb4) collate utf8mb4_0900_ai_ci like :padrao escape '!'
                     or exists (select 1 from tax_nome n where n.termo_id in (f.assunto_id,f.especialidade_id,f.disciplina_id)
                         and convert(n.nome using utf8mb4) collate utf8mb4_0900_ai_ci like :padrao escape '!')
                     or convert(b.titulo using utf8mb4) collate utf8mb4_0900_ai_ci like :padrao escape '!')
            ), calibradas as (
              select t.*, case when coalesce(respostas, 0) < :minimo then declarada
                    when taxa >= :facil then 'EASY' when taxa >= :media then 'REGULAR' else 'HARD' end efetiva
              from taxas t
            )
            select %s from calibradas where (:dificuldade = '' or efetiva = :dificuldade)
            """;

    @Transactional(readOnly = true)
    public Resultado listar(ContaAutenticada usuario, int page, int size, String sort, String busca, String materia,
                            String dificuldade, String origem, String acervo) {
        boolean admin = switch (usuario.papel()) {
            case ADMIN -> true;
            case PROFESSOR -> false;
            default -> throw new AccessDeniedException("Acesso restrito ao painel");
        };
        if (!List.of("", "Fácil", "Médio", "Difícil").contains(dificuldade)
                || !List.of("", "AVULSA", "PROVA").contains(origem)
                || !List.of("", "OFICIAL", "PROPRIA").contains(acervo)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Filtro de questões inválido");
        }
        var pedido = Pagina.pedido(page, size, sort, "sorteio", "padrao", "numero", "tituloProva", "materia",
                "enunciado", "dificuldade", "taxaAcerto");
        var ordem = pedido.getSort().iterator().next();
        // Somente expressões conhecidas entram no ORDER BY. Os demais valores são parâmetros SQL.
        String coluna = switch (ordem.getProperty()) {
            case "tituloProva" -> "titulo";
            case "dificuldade" -> "field(efetiva, 'EASY','REGULAR','HARD')";
            case "taxaAcerto" -> "taxa";
            case "padrao" -> "criada";
            case "sorteio" -> "rand()";
            default -> ordem.getProperty();
        };
        var params = new MapSqlParameterSource()
                .addValue("admin", admin).addValue("usuario", usuario.contaId())
                .addValue("minimo", CalibracaoDificuldade.MINIMO_RESPOSTAS)
                .addValue("facil", CalibracaoDificuldade.LIMITE_FACIL)
                .addValue("media", CalibracaoDificuldade.LIMITE_DIFICIL)
                .addValue("padrao", "%" + busca.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%")
                .addValue("busca", busca.trim()).addValue("materia", materia).addValue("origem", origem).addValue("acervo", acervo)
                .addValue("dificuldade", dificuldade.isBlank() ? "" : PointsEnum.fromString(dificuldade).name())
                .addValue("size", size).addValue("offset", pedido.getOffset());
        var grupos = jdbc.query(BASE + "select materia, count(*) from banco group by materia order by materia",
                params, (rs, i) -> new Grupo(rs.getString(1), rs.getLong(2)));
        long total = grupos.stream().mapToLong(Grupo::quantidade).sum();
        var materias = grupos.stream().map(Grupo::materia).filter(m -> m != null && !m.isBlank()).toList();
        long filtradas = busca.isBlank() && materia.isEmpty() && origem.isEmpty() && acervo.isEmpty() && dificuldade.isBlank()
                ? total : jdbc.queryForObject(FILTRADAS.formatted("count(*)"), params, Long.class);
        var linhas = jdbc.query(FILTRADAS.formatted("*") + " order by " + coluna
                + (ordem.isAscending() ? " asc" : " desc") + ", prova, numero, id limit :size offset :offset",
                params, (rs, i) -> {
                    String prova = rs.getString("prova");
                    String declarada = rs.getString("declarada");
                    return new QuestaoBancoDTO(rs.getString("id"), OrigemQuestao.valueOf(rs.getString("origem")),
                            rs.getInt("numero"), prova == null ? null : UUID.fromString(prova), rs.getString("titulo"),
                            rs.getString("enunciado"), rs.getString("materia"),
                            declarada == null ? null : PointsEnum.valueOf(declarada),
                            CalibracaoDificuldade.de(rs.getLong("respostas"), rs.getLong("acertos")),
                            new BancoEditorialService.Ficha(rs.getString("disciplina"), rs.getString("especialidade"),
                                    rs.getString("assunto"), rs.getString("resolucao"), rs.getString("referencia")),
                            rs.getLong("pendencias"), rs.getBoolean("editavel"), rs.getBoolean("oficial"));
                });
        return new Resultado(linhas, filtradas, page, size, total, materias);
    }

    private record Grupo(String materia, long quantidade) {}
}
