-- Jobs que devem rodar uma única vez, mesmo com várias instâncias (ver ExecucaoUnica).
CREATE TABLE IF NOT EXISTS job_executado (
    nome VARCHAR(100) NOT NULL,
    executado_em DATETIME(6) NOT NULL,
    PRIMARY KEY (nome)
);
