-- Nulo significa que o segmento ainda não foi escolhido. A exclusão de um segmento vazio devolve o rascunho a esse estado.
ALTER TABLE exam_drafts ADD COLUMN segmento_id BIGINT NULL,
    ADD CONSTRAINT fk_exam_draft_segmento FOREIGN KEY (segmento_id) REFERENCES segmento(id) ON DELETE SET NULL;
UPDATE exam_drafts SET segmento_id = 1;
