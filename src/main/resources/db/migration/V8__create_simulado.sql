CREATE TABLE IF NOT EXISTS simulado (
    id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    disciplina VARCHAR(255) NULL,
    topico VARCHAR(255) NULL,
    duracao_minutos INT NULL,
    criado_em DATETIME(6) NOT NULL,
    prazo DATETIME(6) NULL,
    rascunho_salvo_em DATETIME(6) NULL,
    finalizado_em DATETIME(6) NULL,
    envio_automatico BIT(1) NOT NULL DEFAULT b'0',
    acertos INT NULL,
    total_questoes INT NULL,
    refeito_de BINARY(16) NULL,
    PRIMARY KEY (id),
    INDEX idx_simulado_student_criado (student_id, criado_em),
    INDEX idx_simulado_pendente (finalizado_em, prazo)
);

-- prova_questao_id sem chave estrangeira: editar uma prova recria as questões com ids novos, e o simulado
-- continua existindo (a questão some dele).
CREATE TABLE IF NOT EXISTS simulado_questao (
    id BINARY(16) NOT NULL,
    simulado_id BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    ordem INT NOT NULL,
    resposta_escolhida CHAR(1) NULL,
    acertou BIT(1) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_simulado_questao_simulado FOREIGN KEY (simulado_id) REFERENCES simulado (id),
    INDEX idx_simulado_questao_simulado_ordem (simulado_id, ordem)
);
