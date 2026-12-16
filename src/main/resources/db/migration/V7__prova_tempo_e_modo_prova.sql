-- A tabela prova é criada pelo Hibernate (ddl-auto), não por migration. Num banco novo ela ainda não existe
-- quando o Flyway roda: aí as colunas abaixo são criadas pelo Hibernate junto com a tabela.
SET @tem_prova = (SELECT COUNT(*) FROM information_schema.TABLES
                  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'prova');

SET @tem_coluna = (SELECT COUNT(*) FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'prova' AND COLUMN_NAME = 'duracao_minutos');
SET @ddl = IF(@tem_prova = 1 AND @tem_coluna = 0,
              'ALTER TABLE prova ADD COLUMN duracao_minutos INT NULL', 'DO 0');
PREPARE comando FROM @ddl;
EXECUTE comando;
DEALLOCATE PREPARE comando;

SET @tem_coluna = (SELECT COUNT(*) FROM information_schema.COLUMNS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'prova' AND COLUMN_NAME = 'gabarito_ao_final');
SET @ddl = IF(@tem_prova = 1 AND @tem_coluna = 0,
              'ALTER TABLE prova ADD COLUMN gabarito_ao_final BIT(1) NOT NULL DEFAULT b''0''', 'DO 0');
PREPARE comando FROM @ddl;
EXECUTE comando;
DEALLOCATE PREPARE comando;

-- Sem chave estrangeira para prova: a tabela pode ainda não existir (ver acima).
CREATE TABLE IF NOT EXISTS prova_tentativa (
    id BINARY(16) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    iniciado_em DATETIME(6) NOT NULL,
    prazo DATETIME(6) NULL,
    rascunho_salvo_em DATETIME(6) NULL,
    finalizada_em DATETIME(6) NULL,
    envio_automatico BIT(1) NOT NULL DEFAULT b'0',
    PRIMARY KEY (id),
    CONSTRAINT uq_prova_tentativa_aluno UNIQUE (prova_id, student_id),
    INDEX idx_prova_tentativa_pendente (finalizada_em, prazo)
);

CREATE TABLE IF NOT EXISTS prova_tentativa_resposta (
    tentativa_id BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    resposta_escolhida CHAR(1) NULL,
    CONSTRAINT fk_prova_tentativa_resposta_tentativa FOREIGN KEY (tentativa_id) REFERENCES prova_tentativa (id)
);
