-- Planos sem pagamento (M4, etapas B1 e B2 de docs/roadmap/cobranca.md). Nenhuma operação é negada por eles ainda.
CREATE TABLE plano (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    publico VARCHAR(16) NOT NULL,
    nome VARCHAR(80) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
    descricao VARCHAR(300) NOT NULL,
    gratuito BOOLEAN NOT NULL DEFAULT FALSE,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    revisao BIGINT NOT NULL DEFAULT 0,
    -- Um único gratuito por público: é a base de toda conta daquele público.
    gratuito_de VARCHAR(16) GENERATED ALWAYS AS (IF(gratuito, publico, NULL)) STORED,
    UNIQUE KEY uk_plano_nome (publico, nome),
    UNIQUE KEY uk_plano_gratuito (gratuito_de)
);

-- limite só existe no modo LIMITADO. O período de cada recurso é fixo no código.
CREATE TABLE plano_beneficio (
    plano_id BIGINT NOT NULL,
    recurso VARCHAR(24) NOT NULL,
    modo VARCHAR(16) NOT NULL,
    limite INT NULL,
    PRIMARY KEY (plano_id, recurso),
    FOREIGN KEY (plano_id) REFERENCES plano(id) ON DELETE CASCADE
);

-- Um segmento presente em algum plano não pode ser excluído.
CREATE TABLE plano_segmento (
    plano_id BIGINT NOT NULL,
    segmento_id BIGINT NOT NULL,
    PRIMARY KEY (plano_id, segmento_id),
    FOREIGN KEY (plano_id) REFERENCES plano(id) ON DELETE CASCADE,
    FOREIGN KEY (segmento_id) REFERENCES segmento(id)
);

-- Titular pessoa. Instituições chegam com a M6.
CREATE TABLE conta_comercial (
    usuario_id BIGINT PRIMARY KEY,
    publico VARCHAR(16) NOT NULL,
    criada_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE CASCADE
);

-- fim é exclusivo e nulo só na transição (LEGADO). legado vale 1 só na transição e garante uma por conta. Não é
-- coluna gerada porque o MySQL não aceita a exclusão em cascata sobre a base de uma coluna gerada.
CREATE TABLE concessao_acesso (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    plano_id BIGINT NOT NULL,
    tipo VARCHAR(16) NOT NULL,
    motivo VARCHAR(300) NOT NULL,
    inicio TIMESTAMP(6) NOT NULL,
    fim TIMESTAMP(6) NULL,
    autor BIGINT NULL,
    criada_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    revogada_em TIMESTAMP(6) NULL,
    revogada_por BIGINT NULL,
    motivo_revogacao VARCHAR(300) NULL,
    legado TINYINT NULL,
    UNIQUE KEY uk_concessao_legado (usuario_id, legado),
    INDEX idx_concessao_usuario (usuario_id, id),
    FOREIGN KEY (usuario_id) REFERENCES conta_comercial(usuario_id) ON DELETE CASCADE,
    FOREIGN KEY (plano_id) REFERENCES plano(id)
);

-- Sem chave estrangeira: o registro permanece depois da exclusão do plano ou da conta.
CREATE TABLE acesso_historico (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alvo VARCHAR(16) NOT NULL,
    alvo_id BIGINT NOT NULL,
    autor BIGINT NOT NULL,
    acao VARCHAR(24) NOT NULL,
    anterior VARCHAR(1000) NOT NULL,
    posterior VARCHAR(1000) NOT NULL,
    criado_em TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_acesso_historico (alvo, alvo_id, id)
);

-- Os limites do gratuito ainda não foram decididos (docs/inventario-comercial.md). Começam sem limite e são
-- ajustados no painel.
INSERT INTO plano (id, publico, nome, descricao, gratuito) VALUES
    (1, 'ALUNO', 'Gratuito', 'Plano de toda conta de aluno.', TRUE),
    (2, 'PROFESSOR', 'Gratuito', 'Plano de toda conta de professor.', TRUE),
    (3, 'ALUNO', 'Transição', 'Preserva o uso das contas de aluno criadas antes dos planos, sem cobrança e sem prazo.', FALSE),
    (4, 'PROFESSOR', 'Transição', 'Preserva o uso das contas de professor criadas antes dos planos, sem cobrança e sem prazo.', FALSE);
INSERT INTO plano_beneficio (plano_id, recurso, modo)
SELECT p.id, r.recurso, 'LIVRE' FROM plano p JOIN (
    SELECT 'ALUNO' publico, 'SIMULADO' recurso UNION ALL SELECT 'ALUNO', 'QUIZ' UNION ALL SELECT 'ALUNO', 'REVISAO'
    UNION ALL SELECT 'ALUNO', 'PROVA_COLEGAS' UNION ALL SELECT 'PROFESSOR', 'PROVA_TURMA' UNION ALL SELECT 'PROFESSOR', 'TURMA'
) r ON r.publico = p.publico;
-- O gratuito começa com Medicina. A transição mantém todos os segmentos que os usuários já veem.
INSERT INTO plano_segmento (plano_id, segmento_id) SELECT p.id, 1 FROM plano p WHERE p.gratuito;
INSERT INTO plano_segmento (plano_id, segmento_id)
SELECT p.id, s.id FROM plano p JOIN segmento s ON s.situacao <> 'RASCUNHO' OR s.id = 1 WHERE NOT p.gratuito;

-- transição:início. Regra aprovada em 21/12/2026. Os comandos podem ser repetidos sem duplicar contas.
INSERT IGNORE INTO conta_comercial (usuario_id, publico)
SELECT id, IF(roles = 'STUDENT', 'ALUNO', 'PROFESSOR') FROM usuarios WHERE roles IN ('STUDENT', 'PROFESSOR');
INSERT IGNORE INTO concessao_acesso (usuario_id, plano_id, tipo, legado, motivo, inicio)
SELECT c.usuario_id, IF(c.publico = 'ALUNO', 3, 4), 'LEGADO', 1,
       'Conta criada antes dos planos. Mantém o uso atual, sem cobrança e sem prazo.', CURRENT_TIMESTAMP(6)
FROM conta_comercial c;
-- transição:fim
