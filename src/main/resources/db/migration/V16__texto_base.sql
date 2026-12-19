ALTER TABLE question_drafts
    ADD COLUMN shared_text_id BINARY(16) NULL,
    ADD COLUMN shared_text TEXT NULL;

ALTER TABLE exam_questions
    ADD COLUMN shared_text_id BINARY(16) NULL,
    ADD COLUMN shared_text TEXT NULL;
