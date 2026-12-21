-- Contas de teste para um banco descartável. A senha de todas é "senha-da-jornada". Nunca execute em um banco com dados reais.
SET @senha = '$2a$10$UJyzweQLqSRjUtETOB24KOQTfW1wM4Rj9IEzDcNeL/.LgfPZx7yZ6';
INSERT INTO usuarios (login, password, roles) VALUES ('admin@jornada.test', @senha, 'ADMIN');
INSERT INTO usuarios (login, password, roles) VALUES ('900000001', @senha, 'PROFESSOR');
INSERT INTO professors (email, name, registration_number, usuario_id)
VALUES ('docente@jornada.test', 'Docente da Jornada', 900000001, LAST_INSERT_ID());
INSERT INTO course (code, name, semester) VALUES ('JORNADA', 'Redes', 1);
