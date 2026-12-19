-- Não inferir identidade por nome ou e-mail. Conflitos ficam sem vínculo para revisão.
ALTER TABLE student ADD COLUMN usuario_id BIGINT NULL,
    ADD UNIQUE KEY uk_student_usuario (usuario_id),
    ADD CONSTRAINT fk_student_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id);
ALTER TABLE professors ADD COLUMN usuario_id BIGINT NULL,
    ADD UNIQUE KEY uk_professors_usuario (usuario_id),
    ADD CONSTRAINT fk_professors_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id);

UPDATE student s
JOIN usuarios u ON u.login = CAST(s.registration_number AS CHAR) AND u.roles = 'STUDENT'
LEFT JOIN usuarios outro ON outro.login = u.login AND outro.id <> u.id
SET s.usuario_id = u.id
WHERE outro.id IS NULL AND BINARY u.login = BINARY CAST(s.registration_number AS CHAR);

UPDATE professors p
JOIN usuarios u ON u.login = CAST(p.registration_number AS CHAR) AND u.roles = 'PROFESSOR'
LEFT JOIN usuarios outro ON outro.login = u.login AND outro.id <> u.id
LEFT JOIN professors duplicado ON duplicado.registration_number = p.registration_number AND duplicado.id <> p.id
SET p.usuario_id = u.id
WHERE outro.id IS NULL AND duplicado.id IS NULL AND BINARY u.login = BINARY CAST(p.registration_number AS CHAR);
