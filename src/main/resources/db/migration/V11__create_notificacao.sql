-- Notificações do aluno. A chave única (destinatario_id, chave_dedup) impede o mesmo aviso duas vezes, inclusive
-- quando duas instâncias do servidor gravam ao mesmo tempo (INSERT IGNORE).
CREATE TABLE IF NOT EXISTS notificacao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    destinatario_id BINARY(16) NOT NULL,
    tipo VARCHAR(40) NOT NULL,
    titulo VARCHAR(200) NOT NULL,
    mensagem VARCHAR(500) NOT NULL,
    link VARCHAR(200) NULL,
    chave_dedup VARCHAR(120) NOT NULL,
    criada_em DATETIME(6) NOT NULL,
    lida_em DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_notificacao_dedup UNIQUE (destinatario_id, chave_dedup),
    INDEX idx_notificacao_lista (destinatario_id, criada_em),
    INDEX idx_notificacao_nao_lidas (destinatario_id, lida_em)
);

-- Uma linha por prova cuja abertura já foi avisada: a instância que grava a linha é a única que envia.
CREATE TABLE IF NOT EXISTS prova_abertura_notificada (
    prova_id BINARY(16) NOT NULL,
    notificada_em DATETIME(6) NOT NULL,
    PRIMARY KEY (prova_id)
);
