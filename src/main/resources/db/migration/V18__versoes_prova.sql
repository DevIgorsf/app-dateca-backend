ALTER TABLE prova
    ADD COLUMN versao INT NOT NULL DEFAULT 1,
    ADD COLUMN versao_anterior_id BINARY(16) NULL,
    ADD COLUMN proxima_versao_id BINARY(16) NULL,
    ADD CONSTRAINT uq_prova_anterior UNIQUE (versao_anterior_id),
    ADD CONSTRAINT fk_prova_anterior FOREIGN KEY (versao_anterior_id) REFERENCES prova(id),
    ADD CONSTRAINT fk_prova_proxima FOREIGN KEY (proxima_versao_id) REFERENCES prova(id);
