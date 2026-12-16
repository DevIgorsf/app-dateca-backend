-- Caderno de erros: uma linha por aluno e questão (a origem, quando a questão foi importada).
-- prova_questao_id sem chave estrangeira: editar a prova recria as questões, e o item passa para outra cópia
-- com a mesma origem.
CREATE TABLE IF NOT EXISTS caderno_item (
    id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    chave_questao BINARY(16) NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    origem_id BINARY(16) NULL,
    topico VARCHAR(255) NOT NULL,
    disciplina VARCHAR(255) NULL,
    caixa INT NOT NULL,
    acertos_seguidos INT NOT NULL,
    proxima_revisao DATE NULL,
    visivel_a_partir DATE NULL,
    erros INT NOT NULL,
    revisoes INT NOT NULL,
    adicionado_em DATETIME(6) NOT NULL,
    ultima_revisao_em DATETIME(6) NULL,
    concluido_em DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_caderno_aluno_questao UNIQUE (student_id, chave_questao),
    INDEX idx_caderno_aluno_revisao (student_id, concluido_em, proxima_revisao)
);
