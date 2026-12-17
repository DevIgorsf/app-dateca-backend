-- Tabelas que até aqui eram criadas só pelo Hibernate (ddl-auto=update), no formato que ele gera hoje.
-- Com esta migration o Flyway monta o esquema inteiro, e onde ele está ligado o Hibernate apenas valida.
--
-- IF NOT EXISTS: em bancos antigos o Hibernate já criou estas tabelas, e aí nada muda. Os nomes de chaves
-- e índices são os que o Hibernate gera, para o esquema ficar igual nos dois caminhos.
-- As tabelas seguem a ordem das chaves estrangeiras.

CREATE TABLE IF NOT EXISTS usuarios (
    id BIGINT NOT NULL AUTO_INCREMENT,
    login VARCHAR(255) DEFAULT NULL,
    password VARCHAR(255) DEFAULT NULL,
    roles ENUM('ADMIN','PROFESSOR','STUDENT') DEFAULT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS student (
    id BINARY(16) NOT NULL,
    email VARCHAR(255) DEFAULT NULL,
    name VARCHAR(255) DEFAULT NULL,
    phone VARCHAR(255) DEFAULT NULL,
    points INT NOT NULL,
    registration_number BIGINT DEFAULT NULL,
    semester INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY UKa0x5qn69y63e6w5a15b70k3db (registration_number)
);

CREATE TABLE IF NOT EXISTS professors (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(255) DEFAULT NULL,
    name VARCHAR(255) DEFAULT NULL,
    phone VARCHAR(255) DEFAULT NULL,
    registration_number BIGINT DEFAULT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS course (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(255) DEFAULT NULL,
    name VARCHAR(255) DEFAULT NULL,
    semester INT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY UKi60mruj0y7a7vs99dqpiye7en (code)
);

CREATE TABLE IF NOT EXISTS course_professor_list (
    course_id BIGINT NOT NULL,
    professor_list_id BIGINT NOT NULL,
    KEY FK8uxyy1faoru17hlgli394ttn (professor_list_id),
    KEY FKd9uu5u71c2njhqv6e5jmjfoed (course_id),
    CONSTRAINT FK8uxyy1faoru17hlgli394ttn FOREIGN KEY (professor_list_id) REFERENCES professors (id),
    CONSTRAINT FKd9uu5u71c2njhqv6e5jmjfoed FOREIGN KEY (course_id) REFERENCES course (id)
);

CREATE TABLE IF NOT EXISTS professors_course_list (
    professor_id BIGINT NOT NULL,
    course_list_id BIGINT NOT NULL,
    KEY FKr8vki57nb2h3a76a04nd1uv47 (course_list_id),
    KEY FK7i8hl32788yw1quvoxphom2wt (professor_id),
    CONSTRAINT FK7i8hl32788yw1quvoxphom2wt FOREIGN KEY (professor_id) REFERENCES professors (id),
    CONSTRAINT FKr8vki57nb2h3a76a04nd1uv47 FOREIGN KEY (course_list_id) REFERENCES course (id)
);

CREATE TABLE IF NOT EXISTS question (
    id BIGINT NOT NULL AUTO_INCREMENT,
    points_enum ENUM('EASY','HARD','REGULAR') DEFAULT NULL,
    question_type_enum ENUM('MULTIPLE_CHOICE','OPEN','SELF_EVALUATION') DEFAULT NULL,
    statement TEXT,
    course_id BIGINT NOT NULL,
    professor_create_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    KEY FKnbqlwvoi94mkynn6c3r5h8dlg (course_id),
    KEY FK13nh48lawfjy7cvqlc9bgwqfy (professor_create_id),
    CONSTRAINT FK13nh48lawfjy7cvqlc9bgwqfy FOREIGN KEY (professor_create_id) REFERENCES professors (id),
    CONSTRAINT FKnbqlwvoi94mkynn6c3r5h8dlg FOREIGN KEY (course_id) REFERENCES course (id)
);

CREATE TABLE IF NOT EXISTS question_multiple_choice (
    alternativea TEXT,
    alternativeb TEXT,
    alternativec TEXT,
    alternatived TEXT,
    alternativee TEXT,
    correct_answer VARCHAR(1) DEFAULT NULL,
    id BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT FK7y2qqxvjta4akuk8v7y7xyvgc FOREIGN KEY (id) REFERENCES question (id)
);

CREATE TABLE IF NOT EXISTS image_question (
    id BIGINT NOT NULL AUTO_INCREMENT,
    imagem LONGBLOB NOT NULL,
    nome VARCHAR(255) DEFAULT NULL,
    question_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    KEY FKc7dx0ipnvhy358snmb92ghvsh (question_id),
    CONSTRAINT FKc7dx0ipnvhy358snmb92ghvsh FOREIGN KEY (question_id) REFERENCES question (id)
);

CREATE TABLE IF NOT EXISTS question_answer_result (
    id BIGINT NOT NULL AUTO_INCREMENT,
    correct BIT(1) NOT NULL,
    prova_questao_id BINARY(16) DEFAULT NULL,
    question_id BIGINT DEFAULT NULL,
    PRIMARY KEY (id),
    KEY FKl0cnu9fehdh64axw6fv6je93y (question_id),
    CONSTRAINT FKl0cnu9fehdh64axw6fv6je93y FOREIGN KEY (question_id) REFERENCES question (id)
);

-- Já inclui duracao_minutos e gabarito_ao_final: num banco novo a V7 não as criou, porque prova ainda não existia.
CREATE TABLE IF NOT EXISTS prova (
    id BINARY(16) NOT NULL,
    capa_url LONGTEXT,
    criada_em DATETIME(6) NOT NULL,
    criador_id BINARY(16) NOT NULL,
    data_abertura DATE DEFAULT NULL,
    data_encerramento DATE DEFAULT NULL,
    descricao TEXT,
    dificuldade ENUM('EASY','HARD','REGULAR') DEFAULT NULL,
    disciplina VARCHAR(255) DEFAULT NULL,
    duracao_minutos INT DEFAULT NULL,
    gabarito_ao_final BIT(1) NOT NULL DEFAULT b'0',
    hora_abertura TIME DEFAULT NULL,
    max_participantes INT DEFAULT NULL,
    publicada BIT(1) NOT NULL,
    titulo VARCHAR(255) DEFAULT NULL,
    usuario_importador_id BIGINT DEFAULT NULL,
    visibilidade ENUM('AMIGOS','GRUPO','TODOS') DEFAULT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS prova_questao (
    id BINARY(16) NOT NULL,
    alternativea TEXT,
    alternativeb TEXT,
    alternativec TEXT,
    alternatived TEXT,
    alternativee TEXT,
    comment TEXT,
    correct_answer VARCHAR(1) DEFAULT NULL,
    ordem INT NOT NULL,
    statement TEXT,
    origem_id BINARY(16) DEFAULT NULL,
    prova_id BINARY(16) NOT NULL,
    PRIMARY KEY (id),
    KEY FKxhrp0cfiy4j62x8i0qfnww3e (origem_id),
    KEY FKgihu8vylkmv7w1sw9cd0jiond (prova_id),
    CONSTRAINT FKgihu8vylkmv7w1sw9cd0jiond FOREIGN KEY (prova_id) REFERENCES prova (id),
    CONSTRAINT FKxhrp0cfiy4j62x8i0qfnww3e FOREIGN KEY (origem_id) REFERENCES exam_questions (id)
);

CREATE TABLE IF NOT EXISTS prova_submissao (
    id BINARY(16) NOT NULL,
    acertos INT NOT NULL,
    pontuacao INT NOT NULL,
    respondido_em DATETIME(6) NOT NULL,
    student_id BINARY(16) NOT NULL,
    prova_id BINARY(16) NOT NULL,
    PRIMARY KEY (id),
    KEY FKbbauaclkkmljbtyn0qalq57k2 (prova_id),
    CONSTRAINT FKbbauaclkkmljbtyn0qalq57k2 FOREIGN KEY (prova_id) REFERENCES prova (id)
);

CREATE TABLE IF NOT EXISTS prova_submissao_respostas (
    submissao_id BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    resposta_escolhida VARCHAR(1) DEFAULT NULL,
    KEY FKhi63u73e463t40v7t43sitqbl (submissao_id),
    CONSTRAINT FKhi63u73e463t40v7t43sitqbl FOREIGN KEY (submissao_id) REFERENCES prova_submissao (id)
);

-- As entidades usam o tamanho padrão (255); a V2 e a V3 criaram estas colunas com 100 e o Hibernate as
-- alargava depois. Alargar é seguro com dados e não faz nada onde a coluna já tem 255.
ALTER TABLE exam_drafts MODIFY COLUMN edition VARCHAR(255) DEFAULT NULL;
ALTER TABLE exams MODIFY COLUMN edition VARCHAR(255) DEFAULT NULL;
ALTER TABLE question_image_drafts MODIFY COLUMN content_type VARCHAR(255) NOT NULL;
ALTER TABLE exam_question_images MODIFY COLUMN content_type VARCHAR(255) NOT NULL;

-- friendships não precisa de nada: a V1 já cria a unicidade (requester_id, receiver_id) como uq_friendship_pair.
-- O Hibernate em modo update cria um segundo índice idêntico, que é redundante.
