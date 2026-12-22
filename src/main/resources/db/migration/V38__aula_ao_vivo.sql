-- G2: aula ao vivo. O professor projeta uma prova aplicada à turma, uma questão por vez, e os alunos respondem no
-- celular. No fim, as respostas viram a entrega de cada aluno na prova.

CREATE TABLE aula_ao_vivo (
    id BINARY(16) NOT NULL,
    turma_id CHAR(36) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    docente BIGINT NOT NULL,
    -- Posição da questão atual na prova, a partir de 0.
    questao INT NOT NULL,
    fase VARCHAR(12) NOT NULL,
    fase_desde DATETIME(6) NOT NULL,
    criada_em DATETIME(6) NOT NULL,
    encerrada_em DATETIME(6) NULL,
    -- Uma aula aberta por turma: a coluna só tem valor enquanto a aula não encerra.
    turma_aberta CHAR(36) GENERATED ALWAYS AS (CASE WHEN encerrada_em IS NULL THEN turma_id END) STORED,
    PRIMARY KEY (id),
    CONSTRAINT uq_aula_ao_vivo_turma_aberta UNIQUE (turma_aberta),
    INDEX idx_aula_ao_vivo_turma (turma_id, criada_em)
);

CREATE TABLE aula_ao_vivo_resposta (
    aula_id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    -- Letra original da questão: a aula mostra as alternativas sem embaralhar.
    alternativa CHAR(1) NOT NULL,
    acertou BOOLEAN NOT NULL,
    pontos INT NOT NULL,
    respondida_em DATETIME(6) NOT NULL,
    PRIMARY KEY (aula_id, student_id, prova_questao_id),
    CONSTRAINT fk_aula_ao_vivo_resposta FOREIGN KEY (aula_id) REFERENCES aula_ao_vivo (id) ON DELETE CASCADE
);
