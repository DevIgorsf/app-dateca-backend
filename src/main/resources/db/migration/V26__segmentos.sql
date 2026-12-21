-- O nome não distingue maiúsculas nem acentos.
CREATE TABLE segmento (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nome VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
    descricao VARCHAR(300) NOT NULL,
    ordem INT NOT NULL,
    situacao VARCHAR(16) NOT NULL,
    revisao BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_segmento_nome (nome)
);
INSERT INTO segmento (id, nome, descricao, ordem, situacao)
VALUES (1, 'Medicina', 'Processos seletivos de residência médica e concursos da área.', 1, 'ATIVO');

-- Sem chave estrangeira: o registro permanece depois da exclusão do segmento.
CREATE TABLE segmento_historico (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    segmento_id BIGINT NOT NULL,
    autor BIGINT NOT NULL,
    acao VARCHAR(16) NOT NULL,
    anterior VARCHAR(500) NOT NULL,
    posterior VARCHAR(500) NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_segmento_historico (segmento_id, id)
);

-- Todo o conteúdo existente é de Medicina. O padrão também vale para conteúdo novo até a importação pedir o segmento.
ALTER TABLE prova ADD COLUMN segmento_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_prova_segmento FOREIGN KEY (segmento_id) REFERENCES segmento(id);
ALTER TABLE question ADD COLUMN segmento_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_question_segmento FOREIGN KEY (segmento_id) REFERENCES segmento(id);
