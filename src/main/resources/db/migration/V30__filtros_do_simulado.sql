-- Filtros usados na montagem. "topico" fica só para os simulados antigos.
ALTER TABLE simulado
    ADD COLUMN especialidade VARCHAR(255) NULL,
    ADD COLUMN assunto VARCHAR(255) NULL,
    ADD COLUMN banca VARCHAR(255) NULL,
    ADD COLUMN ano INT NULL,
    ADD COLUMN situacao VARCHAR(20) NULL;

-- A leitura atual passa a informar a especialidade e o assunto separados do tópico.
CREATE OR REPLACE VIEW tax_questao AS
SELECT q.id, v.versao,
       coalesce(nullif(f.disciplina,''),d.nome,nullif(trim(p.disciplina),'')) disciplina,
       coalesce(nullif(f.assunto,''),nullif(f.especialidade,''),nullif(f.disciplina,''),
                a.nome,nullif(trim(o.topic),''),d.nome,nullif(trim(p.disciplina),''),'Sem tópico') topico,
       coalesce(f.disciplina_id,d.id) disciplina_id, f.especialidade_id,
       CASE WHEN coalesce(nullif(f.assunto,''),nullif(f.especialidade,''),nullif(f.disciplina,'')) IS NULL
            THEN a.id ELSE f.assunto_id END assunto_id,
       nullif(f.especialidade,'') especialidade,
       CASE WHEN coalesce(nullif(f.assunto,''),nullif(f.especialidade,''),nullif(f.disciplina,'')) IS NULL
            THEN coalesce(a.nome,nullif(trim(o.topic),'')) ELSE nullif(f.assunto,'') END assunto
FROM prova_questao q JOIN prova p ON p.id=q.prova_id
JOIN tax_versao v ON v.id=1
LEFT JOIN exam_questions o ON o.id=q.origem_id
LEFT JOIN tax_ficha f ON f.questao=bin_to_uuid(q.id)
LEFT JOIN tax_nome nd ON nd.nivel='DISCIPLINA' AND nd.nome=trim(p.disciplina)
LEFT JOIN tax_termo d ON d.id=nd.termo_id
LEFT JOIN tax_nome na ON na.nivel='ASSUNTO' AND na.nome=trim(o.topic)
LEFT JOIN tax_termo a ON a.id=na.termo_id;
