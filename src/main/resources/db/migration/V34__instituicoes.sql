-- Instituições e contratos institucionais (M6, entrega I1). Cadastrados pela administração, sem pagamento.
CREATE TABLE instituicao (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nome VARCHAR(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
    -- CNPJ só com dígitos, opcional.
    documento CHAR(14) NULL,
    situacao VARCHAR(10) NOT NULL DEFAULT 'ATIVA',
    criada_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    autor BIGINT NOT NULL,
    UNIQUE KEY uk_instituicao_nome (nome),
    UNIQUE KEY uk_instituicao_documento (documento)
);

-- Vagas e segmentos por período. inicio e fim são dias no fuso dos alunos, os dois inclusivos.
-- Encerrar antes do fim grava encerrado_em; contratos de uma instituição não se sobrepõem.
CREATE TABLE contrato_institucional (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instituicao_id BIGINT NOT NULL,
    inicio DATE NOT NULL,
    fim DATE NOT NULL,
    vagas_professor INT NOT NULL,
    vagas_aluno INT NOT NULL,
    observacao VARCHAR(300) NOT NULL DEFAULT '',
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    autor BIGINT NOT NULL,
    encerrado_em TIMESTAMP(6) NULL,
    encerrado_por BIGINT NULL,
    motivo_encerramento VARCHAR(300) NULL,
    KEY ix_contrato_instituicao (instituicao_id, inicio),
    FOREIGN KEY (instituicao_id) REFERENCES instituicao(id)
);

-- Um segmento presente em algum contrato não pode ser excluído.
CREATE TABLE contrato_segmento (
    contrato_id BIGINT NOT NULL,
    segmento_id BIGINT NOT NULL,
    PRIMARY KEY (contrato_id, segmento_id),
    FOREIGN KEY (contrato_id) REFERENCES contrato_institucional(id) ON DELETE CASCADE,
    FOREIGN KEY (segmento_id) REFERENCES segmento(id)
);

CREATE TABLE instituicao_historico (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instituicao_id BIGINT NOT NULL,
    autor BIGINT NOT NULL,
    acao VARCHAR(24) NOT NULL,
    anterior VARCHAR(1000) NOT NULL,
    posterior VARCHAR(1000) NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY ix_instituicao_historico (instituicao_id, id),
    FOREIGN KEY (instituicao_id) REFERENCES instituicao(id)
);
