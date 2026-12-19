-- O identificador permanece no histórico mesmo quando o rascunho perde a questão.
ALTER TABLE exam_questions ADD COLUMN source_draft_question_id BINARY(16) NULL;

-- Vincula apenas correspondências únicas na publicação atual de cada importação.
UPDATE exam_questions q
JOIN import_jobs j ON j.published_exam_id = q.exam_id
JOIN exam_drafts d ON d.import_job_id = j.id
JOIN question_drafts r ON r.exam_draft_id = d.id AND r.number = q.number
LEFT JOIN question_drafts r2 ON r2.exam_draft_id = d.id AND r2.number = r.number AND r2.id <> r.id
LEFT JOIN exam_questions q2 ON q2.exam_id = q.exam_id AND q2.number = q.number AND q2.id <> q.id
SET q.source_draft_question_id = r.id
WHERE r2.id IS NULL AND q2.id IS NULL;
