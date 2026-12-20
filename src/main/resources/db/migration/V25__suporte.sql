ALTER TABLE usuarios
    ADD COLUMN bloqueado BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN convite_pendente BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN revisao_acesso BIGINT NOT NULL DEFAULT 0;

CREATE TABLE suporte_historico (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alvo BIGINT NOT NULL,
    autor BIGINT NOT NULL,
    acao VARCHAR(24) NOT NULL,
    motivo VARCHAR(300) NOT NULL,
    anterior VARCHAR(120) NOT NULL,
    posterior VARCHAR(120) NOT NULL,
    correlacao CHAR(36) NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_suporte_alvo(alvo, id)
);
