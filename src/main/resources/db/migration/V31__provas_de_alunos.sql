-- M3: provas entre colegas com questões do banco, desafios públicos, denúncia e retirada pelo painel.

-- Questão do banco oficial copiada para a prova de um aluno. A cópia guarda de onde veio para ser trocada na edição.
ALTER TABLE prova_questao ADD COLUMN banco_questao_id BINARY(16) NULL;

-- Retirada pela administração depois de uma denúncia. Só o autor continua vendo a prova, com o motivo.
ALTER TABLE prova
    ADD COLUMN retirada_em DATETIME(6) NULL,
    ADD COLUMN retirada_motivo VARCHAR(500) NULL,
    ADD COLUMN retirada_por BIGINT NULL;

CREATE TABLE prova_denuncia (
    id BINARY(16) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    motivo VARCHAR(30) NOT NULL,
    detalhe VARCHAR(500) NULL,
    criada_em DATETIME(6) NOT NULL,
    situacao VARCHAR(20) NOT NULL,
    resolvida_em DATETIME(6) NULL,
    resolvida_por BIGINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_prova_denuncia_aluno UNIQUE (prova_id, student_id),
    CONSTRAINT fk_prova_denuncia_prova FOREIGN KEY (prova_id) REFERENCES prova (id) ON DELETE CASCADE
);

CREATE INDEX idx_prova_denuncia_situacao ON prova_denuncia (situacao, criada_em);

-- "Grupo específico" nunca teve grupos e deixava a prova aberta a todos. Passa a valer só para os amigos do autor.
UPDATE prova SET visibilidade = 'AMIGOS' WHERE visibilidade = 'GRUPO';
