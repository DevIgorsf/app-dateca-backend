-- Resultado de cada questão respondida (prova, simulado ou revisão).
-- Sem FK para as tabelas de prova: elas são criadas pelo Hibernate e podem não existir quando o Flyway roda.
-- O preenchimento com as submissões antigas é feito pelo DesempenhoBackfill (Java), não aqui.
CREATE TABLE IF NOT EXISTS desempenho_questao (
    id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    origem_id BINARY(16) NULL,
    topico VARCHAR(255) NOT NULL,
    disciplina VARCHAR(255) NULL,
    acertou BOOLEAN NOT NULL,
    respondida BOOLEAN NOT NULL,
    fonte VARCHAR(20) NOT NULL,
    referencia_id BINARY(16) NOT NULL,
    respondido_em DATETIME(6) NOT NULL,
    dia DATE NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_desempenho_referencia_questao UNIQUE (fonte, referencia_id, prova_questao_id),
    INDEX idx_desempenho_student_dia (student_id, dia),
    INDEX idx_desempenho_topico_dia (topico, dia),
    INDEX idx_desempenho_prova (prova_id)
);
