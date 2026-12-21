-- Decisão da administração sobre os rascunhos que professores importaram. professor_id guarda o autor original.
ALTER TABLE import_jobs
    ADD COLUMN professor_id BIGINT NULL,
    ADD COLUMN destino VARCHAR(16) NULL,
    ADD COLUMN decidido_por BIGINT NULL,
    ADD COLUMN decidido_em DATETIME(6) NULL,
    ADD COLUMN observacao VARCHAR(300) NULL,
    ADD INDEX idx_import_jobs_professor (professor_id);
