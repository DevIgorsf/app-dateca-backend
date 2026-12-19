-- IDs de avulsas são decimais. IDs de questões de prova são UUIDs.
CREATE TABLE banco_editorial (
    questao VARCHAR(36) PRIMARY KEY,
    disciplina VARCHAR(100) NOT NULL DEFAULT '',
    especialidade VARCHAR(100) NOT NULL DEFAULT '',
    assunto VARCHAR(100) NOT NULL DEFAULT '',
    resolucao TEXT NULL,
    referencia TEXT NULL
);

CREATE TABLE questao_revisao (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    questao VARCHAR(36) NOT NULL,
    usuario_id BIGINT NOT NULL,
    motivo VARCHAR(32) NOT NULL,
    descricao VARCHAR(1200) NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'ABERTA',
    parecer VARCHAR(1200) NULL,
    criada_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizada_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_revisao_estado (estado, criada_em),
    INDEX idx_revisao_questao (questao, estado),
    UNIQUE KEY uq_revisao_autor (questao, usuario_id)
);
