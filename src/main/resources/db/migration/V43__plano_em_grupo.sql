-- Plano em grupo (até 5 alunos). O titular recebe a liberação do plano; os membros entram pelo código dele e têm os
-- benefícios enquanto a liberação do titular vale. Uma conta é membro de um só grupo.
ALTER TABLE plano ADD COLUMN grupo BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE grupo_acesso (
    titular_id BIGINT PRIMARY KEY,
    codigo CHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_grupo_acesso_codigo (codigo),
    FOREIGN KEY (titular_id) REFERENCES conta_comercial(usuario_id) ON DELETE CASCADE
);

CREATE TABLE grupo_membro (
    conta_id BIGINT PRIMARY KEY,
    titular_id BIGINT NOT NULL,
    entrou_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_grupo_membro_titular (titular_id, entrou_em),
    FOREIGN KEY (conta_id) REFERENCES conta_comercial(usuario_id) ON DELETE CASCADE,
    FOREIGN KEY (titular_id) REFERENCES grupo_acesso(titular_id) ON DELETE CASCADE
);
