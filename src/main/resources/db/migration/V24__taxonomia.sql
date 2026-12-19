CREATE TABLE tax_versao (id INT PRIMARY KEY, versao BIGINT NOT NULL);
INSERT INTO tax_versao VALUES (1,1);

CREATE TABLE tax_termo (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nivel VARCHAR(16) NOT NULL,
    nome VARCHAR(100) NOT NULL,
    destino BIGINT NULL,
    FOREIGN KEY (destino) REFERENCES tax_termo(id),
    KEY ix_tax_termo (nivel,nome)
);
CREATE TABLE tax_nome (
    nivel VARCHAR(16) NOT NULL,
    nome VARCHAR(100) NOT NULL,
    termo_id BIGINT NOT NULL,
    PRIMARY KEY(nivel,nome),
    FOREIGN KEY (termo_id) REFERENCES tax_termo(id)
);
INSERT INTO tax_termo(nivel,nome)
    SELECT 'DISCIPLINA',trim(disciplina) FROM banco_editorial WHERE trim(disciplina)<>''
    UNION SELECT 'ESPECIALIDADE',trim(especialidade) FROM banco_editorial WHERE trim(especialidade)<>''
    UNION SELECT 'ASSUNTO',trim(assunto) FROM banco_editorial WHERE trim(assunto)<>'';
INSERT INTO tax_nome SELECT nivel,nome,id FROM tax_termo;

ALTER TABLE desempenho_questao
    ADD COLUMN classificacao_versao BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN disciplina_id BIGINT,
    ADD COLUMN especialidade_id BIGINT,
    ADD COLUMN assunto_id BIGINT;

CREATE VIEW tax_ficha AS
SELECT f.questao, f.resolucao, f.referencia,
       coalesce(d.nome,f.disciplina) disciplina, coalesce(e.nome,f.especialidade) especialidade,
       coalesce(a.nome,f.assunto) assunto, d.id disciplina_id, e.id especialidade_id, a.id assunto_id
FROM banco_editorial f
LEFT JOIN tax_nome nd ON nd.nivel='DISCIPLINA' AND nd.nome=f.disciplina
LEFT JOIN tax_termo d ON d.id=nd.termo_id
LEFT JOIN tax_nome ne ON ne.nivel='ESPECIALIDADE' AND ne.nome=f.especialidade
LEFT JOIN tax_termo e ON e.id=ne.termo_id
LEFT JOIN tax_nome na ON na.nivel='ASSUNTO' AND na.nome=f.assunto
LEFT JOIN tax_termo a ON a.id=na.termo_id;

CREATE VIEW tax_questao AS
SELECT q.id, v.versao,
       coalesce(nullif(f.disciplina,''),d.nome,nullif(trim(p.disciplina),'')) disciplina,
       coalesce(nullif(f.assunto,''),nullif(f.especialidade,''),nullif(f.disciplina,''),
                a.nome,nullif(trim(o.topic),''),d.nome,nullif(trim(p.disciplina),''),'Sem tópico') topico,
       coalesce(f.disciplina_id,d.id) disciplina_id, f.especialidade_id,
       CASE WHEN coalesce(nullif(f.assunto,''),nullif(f.especialidade,''),nullif(f.disciplina,'')) IS NULL
            THEN a.id ELSE f.assunto_id END assunto_id
FROM prova_questao q JOIN prova p ON p.id=q.prova_id
JOIN tax_versao v ON v.id=1
LEFT JOIN exam_questions o ON o.id=q.origem_id
LEFT JOIN tax_ficha f ON f.questao=bin_to_uuid(q.id)
LEFT JOIN tax_nome nd ON nd.nivel='DISCIPLINA' AND nd.nome=trim(p.disciplina)
LEFT JOIN tax_termo d ON d.id=nd.termo_id
LEFT JOIN tax_nome na ON na.nivel='ASSUNTO' AND na.nome=trim(o.topic)
LEFT JOIN tax_termo a ON a.id=na.termo_id;
