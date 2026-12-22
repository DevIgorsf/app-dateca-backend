-- Duelo ao vivo entre dois amigos: as mesmas questões do quiz, ao mesmo tempo, com tempo por questão. A linha do
-- tempo é calculada a partir do início e das respostas; a tabela guarda só o convite e o aceite.
CREATE TABLE duelo (
    id BINARY(16) NOT NULL,
    desafiante BINARY(16) NOT NULL,
    desafiado BINARY(16) NOT NULL,
    questoes INT NOT NULL,
    -- CONVIDADO, ACEITO, RECUSADO ou CANCELADO. O convite vencido e o duelo terminado são calculados.
    situacao VARCHAR(10) NOT NULL,
    criado_em DATETIME(6) NOT NULL,
    convite_ate DATETIME(6) NOT NULL,
    -- Início da primeira questão, depois da contagem regressiva.
    inicio DATETIME(6) NULL,
    -- Quando o duelo terminou ou deixou de valer. Nulo enquanto pode estar aberto.
    fim DATETIME(6) NULL,
    PRIMARY KEY (id),
    INDEX idx_duelo_desafiante (desafiante, criado_em),
    INDEX idx_duelo_desafiado (desafiado, criado_em)
);

CREATE TABLE duelo_questao (
    duelo_id BINARY(16) NOT NULL,
    ordem INT NOT NULL,
    questao_id BINARY(16) NOT NULL,
    PRIMARY KEY (duelo_id, ordem),
    CONSTRAINT fk_duelo_questao FOREIGN KEY (duelo_id) REFERENCES duelo (id) ON DELETE CASCADE
);

CREATE TABLE duelo_resposta (
    duelo_id BINARY(16) NOT NULL,
    student_id BINARY(16) NOT NULL,
    ordem INT NOT NULL,
    alternativa CHAR(1) NOT NULL,
    acertou BOOLEAN NOT NULL,
    pontos INT NOT NULL,
    respondida_em DATETIME(6) NOT NULL,
    PRIMARY KEY (duelo_id, student_id, ordem),
    CONSTRAINT fk_duelo_resposta FOREIGN KEY (duelo_id) REFERENCES duelo (id) ON DELETE CASCADE
);

-- Um duelo aberto por aluno: o convite grava os dois aqui, e o fim os libera.
CREATE TABLE duelo_aberto (
    student_id BINARY(16) NOT NULL,
    duelo_id BINARY(16) NOT NULL,
    PRIMARY KEY (student_id),
    CONSTRAINT fk_duelo_aberto FOREIGN KEY (duelo_id) REFERENCES duelo (id) ON DELETE CASCADE
);
