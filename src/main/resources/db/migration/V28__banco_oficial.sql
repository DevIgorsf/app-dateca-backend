-- Provas importadas pela administração formam o banco oficial. As demais questões são próprias do autor.
ALTER TABLE prova ADD COLUMN oficial BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE prova p JOIN usuarios u ON u.id = p.usuario_importador_id SET p.oficial = TRUE
WHERE u.roles = 'ADMIN' AND p.embaralhar_alternativas IS NULL;
