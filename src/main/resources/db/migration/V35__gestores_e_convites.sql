-- Gestores, convites e vagas ocupadas (M6, entrega I2).
-- O gestor entra no painel com o e-mail como login e só vê a área da própria instituição.
ALTER TABLE usuarios MODIFY roles ENUM('ADMIN','PROFESSOR','STUDENT','GESTOR') DEFAULT NULL;

-- Convite por e-mail. Só o resumo do token é gravado. Um convite PENDENTE dentro do prazo reserva a vaga;
-- vencido, recusado ou cancelado, deixa de reservar. A expiração é calculada na leitura.
CREATE TABLE instituicao_convite (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instituicao_id BIGINT NOT NULL,
    papel VARCHAR(10) NOT NULL,
    email VARCHAR(254) NOT NULL,
    token_digest CHAR(64) NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    autor BIGINT NOT NULL,
    expira_em TIMESTAMP(6) NOT NULL,
    situacao VARCHAR(10) NOT NULL DEFAULT 'PENDENTE',
    respondido_em TIMESTAMP(6) NULL,
    conta_id BIGINT NULL,
    UNIQUE KEY uk_convite_token (token_digest),
    KEY ix_convite_instituicao (instituicao_id, situacao),
    KEY ix_convite_email (email, situacao),
    FOREIGN KEY (instituicao_id) REFERENCES instituicao(id)
);

-- Quem aceitou um convite. Uma conta participa de uma instituição por vez; a saída fica registrada.
-- Nome e e-mail são os do momento do aceite.
CREATE TABLE instituicao_membro (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instituicao_id BIGINT NOT NULL,
    conta_id BIGINT NOT NULL,
    papel VARCHAR(10) NOT NULL,
    nome VARCHAR(255) NOT NULL,
    email VARCHAR(254) NOT NULL,
    convite_id BIGINT NOT NULL,
    entrou_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    saiu_em TIMESTAMP(6) NULL,
    saida VARCHAR(10) NULL,
    saida_autor BIGINT NULL,
    conta_ativa BIGINT GENERATED ALWAYS AS (IF(saiu_em IS NULL, conta_id, NULL)) STORED,
    UNIQUE KEY uk_membro_conta_ativa (conta_ativa),
    KEY ix_membro_instituicao (instituicao_id, saiu_em),
    FOREIGN KEY (instituicao_id) REFERENCES instituicao(id),
    FOREIGN KEY (convite_id) REFERENCES instituicao_convite(id)
);
