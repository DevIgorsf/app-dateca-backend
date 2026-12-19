ALTER TABLE prova MODIFY visibilidade ENUM('AMIGOS','GRUPO','TODOS','TURMA') DEFAULT NULL;

CREATE TABLE turma (
    id CHAR(36) PRIMARY KEY,
    docente_id BIGINT NOT NULL,
    nome VARCHAR(120) NOT NULL,
    disciplina VARCHAR(120) NOT NULL,
    periodo VARCHAR(60) NOT NULL,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    convite CHAR(36) UNIQUE,
    validade DATE,
    criada_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (docente_id) REFERENCES usuarios(id)
);

CREATE TABLE turma_matricula (
    turma_id CHAR(36) NOT NULL,
    aluno_id BINARY(16) NOT NULL,
    ativa BOOLEAN NOT NULL,
    PRIMARY KEY (turma_id, aluno_id),
    FOREIGN KEY (turma_id) REFERENCES turma(id),
    FOREIGN KEY (aluno_id) REFERENCES student(id)
);

CREATE TABLE turma_movimento (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    turma_id CHAR(36) NOT NULL,
    aluno_id BINARY(16) NOT NULL,
    autor_id BIGINT NOT NULL,
    entrada BOOLEAN NOT NULL,
    registrado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (turma_id, aluno_id) REFERENCES turma_matricula(turma_id, aluno_id),
    FOREIGN KEY (autor_id) REFERENCES usuarios(id)
);

-- Cada aplicação possui sua própria cópia imutável da prova, incluindo regras e janela.
CREATE TABLE turma_aplicacao (
    prova_id BINARY(16) PRIMARY KEY,
    turma_id CHAR(36) NOT NULL,
    publicada_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (turma_id) REFERENCES turma(id),
    FOREIGN KEY (prova_id) REFERENCES prova(id)
);

CREATE TABLE turma_convocacao (
    prova_id BINARY(16) NOT NULL,
    aluno_id BINARY(16) NOT NULL,
    incluido_por BIGINT NOT NULL,
    incluido_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    dispensado_por BIGINT,
    dispensado_em DATETIME(6),
    PRIMARY KEY (prova_id, aluno_id),
    INDEX idx_convocado (aluno_id, dispensado_em),
    FOREIGN KEY (prova_id) REFERENCES turma_aplicacao(prova_id),
    FOREIGN KEY (aluno_id) REFERENCES student(id),
    FOREIGN KEY (incluido_por) REFERENCES usuarios(id),
    FOREIGN KEY (dispensado_por) REFERENCES usuarios(id)
);
