-- Avisos também para as contas do painel (professor, gestor e administração), escolhas do que receber e push no
-- celular do aluno.
--
-- Cada notificação vai a um aluno (destinatario_id, o perfil acadêmico) ou a uma conta do painel (conta_id). A chave
-- única por caixa continua impedindo o mesmo aviso duas vezes. push_pendente é a fila do Web Push: a tarefa de envio
-- tira a linha da fila antes de chamar o serviço do navegador.
ALTER TABLE notificacao
    MODIFY destinatario_id BINARY(16) NULL,
    ADD COLUMN conta_id BIGINT NULL AFTER destinatario_id,
    ADD COLUMN push_pendente BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT uq_notificacao_conta_dedup UNIQUE (conta_id, chave_dedup),
    ADD INDEX idx_notificacao_conta_lista (conta_id, criada_em),
    ADD INDEX idx_notificacao_push (push_pendente, id),
    ADD INDEX idx_notificacao_criada (criada_em),
    ADD CONSTRAINT ck_notificacao_destinatario CHECK ((destinatario_id IS NULL) <> (conta_id IS NULL));

-- Categorias que o destinatário escolheu não receber. Sem linha, recebe.
CREATE TABLE aviso_silenciado (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    aluno_id BINARY(16) NULL,
    conta_id BIGINT NULL,
    categoria VARCHAR(40) NOT NULL,
    silenciado_em DATETIME(6) NOT NULL,
    UNIQUE KEY uq_silenciado_aluno (aluno_id, categoria),
    UNIQUE KEY uq_silenciado_conta (conta_id, categoria),
    KEY ix_silenciado_categoria (categoria),
    CONSTRAINT ck_silenciado_destinatario CHECK ((aluno_id IS NULL) <> (conta_id IS NULL))
);

-- Aparelhos do aluno inscritos no Web Push. O endereço é do serviço de push do navegador e identifica o aparelho.
CREATE TABLE inscricao_push (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    aluno_id BINARY(16) NOT NULL,
    endpoint VARCHAR(500) CHARACTER SET ascii NOT NULL,
    p256dh VARCHAR(100) CHARACTER SET ascii NOT NULL,
    auth VARCHAR(40) CHARACTER SET ascii NOT NULL,
    criada_em DATETIME(6) NOT NULL,
    UNIQUE KEY uq_inscricao_endpoint (endpoint),
    KEY ix_inscricao_aluno (aluno_id, criada_em),
    CONSTRAINT fk_inscricao_aluno FOREIGN KEY (aluno_id) REFERENCES student (id) ON DELETE CASCADE
);
