-- Piloto (M5). Participa quem tem liberação vigente de um plano marcado como piloto.
ALTER TABLE plano ADD COLUMN piloto BOOLEAN NOT NULL DEFAULT FALSE;

-- Faixas da pesquisa de disposição a pagar, por mês. Só mudam enquanto ninguém respondeu.
CREATE TABLE pesquisa_faixa (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ordem INT NOT NULL,
    rotulo VARCHAR(60) NOT NULL
);
INSERT INTO pesquisa_faixa (ordem, rotulo) VALUES
    (1, 'Não pagaria'), (2, 'Até R$ 19'), (3, 'De R$ 20 a R$ 39'), (4, 'De R$ 40 a R$ 69'), (5, 'R$ 70 ou mais');

-- Uma resposta por conta. faixa_id nulo: preferiu não responder.
CREATE TABLE pesquisa_resposta (
    usuario_id BIGINT PRIMARY KEY,
    plano_id BIGINT NOT NULL,
    faixa_id BIGINT NULL,
    comentario VARCHAR(500) NULL,
    respondida_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (usuario_id) REFERENCES conta_comercial(usuario_id) ON DELETE CASCADE,
    FOREIGN KEY (plano_id) REFERENCES plano(id),
    FOREIGN KEY (faixa_id) REFERENCES pesquisa_faixa(id)
);

-- Cobertura do banco: meta de questões por grande área, editável no painel.
CREATE TABLE cobertura_meta (
    area VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci PRIMARY KEY,
    ordem INT NOT NULL,
    minimo INT NOT NULL
);
INSERT INTO cobertura_meta (area, ordem, minimo) VALUES
    ('Clínica médica', 1, 200), ('Cirurgia', 2, 200), ('Pediatria', 3, 200),
    ('Ginecologia e obstetrícia', 4, 200), ('Medicina preventiva e social', 5, 200);

-- A administração confere o gabarito da versão com o oficial da banca. Uma nova versão precisa de nova conferência.
CREATE TABLE gabarito_conferido (
    prova_id BINARY(16) PRIMARY KEY,
    autor BIGINT NOT NULL,
    conferido_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (prova_id) REFERENCES prova(id) ON DELETE CASCADE
);
