ALTER TABLE prova_questao ADD COLUMN anulada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE questao_revisao ADD COLUMN rodada INT NOT NULL DEFAULT 1;

CREATE TABLE revisao_publicada (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    relato_id BIGINT NOT NULL,
    rodada INT NOT NULL,
    questao CHAR(36) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    titulo VARCHAR(255) NOT NULL,
    versao INT NOT NULL,
    turma VARCHAR(120),
    autor_id BIGINT NOT NULL,
    aprovador_id BIGINT NOT NULL,
    descricao VARCHAR(1200) NOT NULL,
    parecer VARCHAR(1200) NOT NULL,
    comunicado VARCHAR(1200) NOT NULL,
    tipo VARCHAR(16) NOT NULL,
    anterior CHAR(1),
    alternativa CHAR(1),
    enunciado TEXT,
    entregas INT NOT NULL,
    aumentos INT NOT NULL,
    reducoes INT NOT NULL,
    publicada_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uq_decisao (relato_id, rodada),
    INDEX ix_historico (questao, id),
    INDEX ix_autor (autor_id, id)
);
CREATE TABLE revisao_nota (
    revisao_id BIGINT NOT NULL,
    submissao_id BINARY(16) NOT NULL,
    aluno_id BINARY(16) NOT NULL,
    antes INT NOT NULL,
    depois INT NOT NULL,
    PRIMARY KEY (revisao_id, submissao_id),
    INDEX ix_aluno (aluno_id, revisao_id),
    FOREIGN KEY (revisao_id) REFERENCES revisao_publicada(id)
);
