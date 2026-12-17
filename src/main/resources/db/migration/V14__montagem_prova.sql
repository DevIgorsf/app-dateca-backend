-- NULL preserva as provas antigas e as que vieram da importação.
ALTER TABLE prova ADD COLUMN embaralhar_alternativas BIT(1) NULL;
CREATE TABLE prova_questao_imagem (
    questao_id BINARY(16) NOT NULL,
    ordem INT NOT NULL,
    imagem LONGBLOB NOT NULL,
    PRIMARY KEY (questao_id, ordem),
    FOREIGN KEY (questao_id) REFERENCES prova_questao(id) ON DELETE CASCADE
);
