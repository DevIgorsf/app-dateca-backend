-- Conquistas desbloqueadas: a chave primária garante um desbloqueio por aluno e conquista.
CREATE TABLE IF NOT EXISTS conquista_aluno (
    student_id BINARY(16) NOT NULL,
    codigo VARCHAR(40) NOT NULL,
    desbloqueada_em DATETIME(6) NOT NULL,
    PRIMARY KEY (student_id, codigo)
);

-- Meta de questões por semana. Sem linha, vale o padrão (MetaSemanal.PADRAO).
CREATE TABLE IF NOT EXISTS meta_semanal (
    student_id BINARY(16) NOT NULL,
    questoes INT NOT NULL,
    atualizada_em DATETIME(6) NOT NULL,
    PRIMARY KEY (student_id)
);
