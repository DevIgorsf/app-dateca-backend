-- G3: meta semanal coletiva da turma, definida pelo professor. Sem linha, vale o padrão por aluno matriculado.

CREATE TABLE meta_turma (
    turma_id CHAR(36) NOT NULL,
    questoes INT NOT NULL,
    definida_por BIGINT NOT NULL,
    definida_em DATETIME(6) NOT NULL,
    PRIMARY KEY (turma_id)
);

-- G3: desafio rápido. As questões são sorteadas do banco, então o autor também responde.
ALTER TABLE prova ADD COLUMN sorteada BOOLEAN NOT NULL DEFAULT FALSE;
