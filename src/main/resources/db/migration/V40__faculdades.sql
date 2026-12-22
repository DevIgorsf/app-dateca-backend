-- Placar das faculdades: catálogo mantido pela administração e a faculdade escolhida pelo aluno. A sugestão do aluno
-- fica SUGERIDA até a administração aprovar, juntar a outra ou recusar, e só a ATIVA entra no placar.
CREATE TABLE faculdade (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nome VARCHAR(160) NOT NULL,
    sigla VARCHAR(30) NULL,
    cidade VARCHAR(80) NULL,
    uf CHAR(2) NULL,
    situacao VARCHAR(10) NOT NULL,
    sugerida_por BINARY(16) NULL,
    criada_em DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_faculdade_nome (nome),
    KEY ix_faculdade_situacao (situacao, nome)
);

ALTER TABLE student
    ADD COLUMN faculdade_id BIGINT NULL,
    ADD CONSTRAINT fk_student_faculdade FOREIGN KEY (faculdade_id) REFERENCES faculdade (id);
