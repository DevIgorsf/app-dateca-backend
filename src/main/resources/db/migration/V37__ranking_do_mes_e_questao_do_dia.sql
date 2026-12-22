-- G1: o aluno escolhe se aparece nos rankings para os outros. Quem sai continua vendo a própria posição.
ALTER TABLE student ADD COLUMN ranking_oculto BIT(1) NOT NULL DEFAULT b'0';

-- Questão do dia: uma tentativa por aluno e dia de Brasília. A resposta também entra no quiz e no desempenho.
CREATE TABLE questao_do_dia_resposta (
    student_id BINARY(16) NOT NULL,
    dia DATE NOT NULL,
    prova_questao_id BINARY(16) NOT NULL,
    alternativa CHAR(1) NOT NULL,
    acertou BOOLEAN NOT NULL,
    respondida_em DATETIME(6) NOT NULL,
    PRIMARY KEY (student_id, dia)
);
