-- M6, entrega I4: turma da instituição. Nula na turma do próprio professor. A turma continua com o docente que a
-- criou; quem a vê e quem entra nela depende da participação na instituição.
ALTER TABLE turma
    ADD COLUMN instituicao_id BIGINT NULL,
    ADD CONSTRAINT fk_turma_instituicao FOREIGN KEY (instituicao_id) REFERENCES instituicao(id);
