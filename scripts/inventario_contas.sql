-- B0 · Inventário comercial. Somente leitura: a transação recusa qualquer gravação.
-- Execute após V25. O resultado traz apenas totais. Para os IDs das exceções, use auditar_vinculos.sql.
SET SESSION TRANSACTION ISOLATION LEVEL REPEATABLE READ;
START TRANSACTION READ ONLY;

-- 1. Destino proposto de cada conta. Uma conta entra em uma única linha, pelo primeiro motivo que se aplica.
WITH vinculos AS (
  SELECT 'STUDENT' papel, usuario_id, registration_number FROM student
  UNION ALL
  SELECT 'PROFESSOR', usuario_id, registration_number FROM professors
), contas AS (
  SELECT u.roles papel, u.bloqueado, u.convite_pendente, CASE
      WHEN u.roles IS NULL THEN 'PAPEL_AUSENTE'
      WHEN u.login IS NULL THEN 'LOGIN_AUSENTE'
      WHEN EXISTS (SELECT 1 FROM usuarios o WHERE o.login = u.login AND o.id <> u.id) THEN 'LOGIN_DUPLICADO'
      WHEN EXISTS (SELECT 1 FROM vinculos v WHERE v.usuario_id = u.id AND v.papel <> u.roles) THEN 'PAPEL_DIVERGENTE'
      WHEN u.roles = 'ADMIN' THEN NULL
      WHEN NOT EXISTS (SELECT 1 FROM vinculos v WHERE v.usuario_id = u.id) THEN 'CONTA_SEM_PERFIL'
      WHEN NOT EXISTS (SELECT 1 FROM vinculos v WHERE v.usuario_id = u.id
          AND BINARY u.login = BINARY CAST(v.registration_number AS CHAR)) THEN 'MATRICULA_DIVERGENTE'
      WHEN (SELECT COUNT(*) FROM vinculos v WHERE v.papel = u.roles AND v.registration_number =
          (SELECT x.registration_number FROM vinculos x WHERE x.usuario_id = u.id)) > 1 THEN 'MATRICULA_DUPLICADA'
    END motivo
  FROM usuarios u
)
SELECT COALESCE(papel, 'SEM_PAPEL') papel,
       CASE WHEN motivo IS NOT NULL THEN 'REVISAR_SEM_COBRANCA' WHEN papel = 'ADMIN' THEN 'FORA_DO_CATALOGO'
            WHEN papel = 'STUDENT' THEN 'ALUNO_GRATUITO' ELSE 'PROFESSOR_GRATUITO' END destino,
       COALESCE(motivo, '-') motivo, COUNT(*) contas, CAST(SUM(bloqueado) AS SIGNED) bloqueadas,
       CAST(SUM(convite_pendente) AS SIGNED) convites_pendentes
FROM contas GROUP BY 1, 2, 3 ORDER BY 1, 2, 3;

-- 2. Conferência por perfil, contada direto nas tabelas. A soma de "contas" deve bater com o relatório 1.
SELECT papel, SUM(conta) contas, SUM(perfil) perfis, SUM(vinculado) perfis_com_conta,
       SUM(perfil) - SUM(vinculado) perfis_sem_conta
FROM (
  SELECT COALESCE(roles, 'SEM_PAPEL') papel, 1 conta, 0 perfil, 0 vinculado FROM usuarios
  UNION ALL SELECT 'STUDENT', 0, 1, usuario_id IS NOT NULL FROM student
  UNION ALL SELECT 'PROFESSOR', 0, 1, usuario_id IS NOT NULL FROM professors
) linhas GROUP BY papel ORDER BY papel;

-- 3. Uso por perfil e operação. Mediana, p90 e máximo consideram só as contas que usaram nos últimos 30 dias.
WITH eventos AS (
  SELECT s.usuario_id conta, 'PROVA_ENTREGUE' operacao, e.respondido_em quando
    FROM prova_submissao e JOIN student s ON s.id = e.student_id
  UNION ALL SELECT s.usuario_id, 'SIMULADO_CRIADO', e.criado_em FROM simulado e JOIN student s ON s.id = e.student_id
  UNION ALL SELECT s.usuario_id, IF(e.fonte = 'QUIZ', 'QUESTAO_QUIZ', 'QUESTAO_REVISADA'), e.respondido_em
    FROM desempenho_questao e JOIN student s ON s.id = e.student_id WHERE e.fonte IN ('QUIZ', 'REVISAO')
  -- Corrigir uma prova cria outra versão, que não conta como prova nova.
  UNION ALL SELECT s.usuario_id, 'PROVA_PESSOAL_CRIADA', e.criada_em FROM prova e JOIN student s ON s.id = e.criador_id
    WHERE e.usuario_importador_id IS NULL AND e.versao_anterior_id IS NULL
  UNION ALL SELECT usuario_importador_id, IF(embaralhar_alternativas IS NULL, 'PROVA_IMPORTADA_PUBLICADA', 'PROVA_MONTADA'),
    criada_em FROM prova WHERE usuario_importador_id IS NOT NULL AND versao_anterior_id IS NULL
  -- Inclui importação com erro ou excluída, porque o processamento já ocorreu.
  UNION ALL SELECT created_by_user_id, 'ARQUIVO_IMPORTADO', created_at FROM import_jobs
  UNION ALL SELECT docente_id, 'TURMA_CRIADA', criada_em FROM turma
), por_conta AS (
  SELECT u.roles papel, e.operacao, e.conta, COUNT(*) historico,
         SUM(e.quando >= UTC_TIMESTAMP() - INTERVAL 30 DAY) recente
  FROM eventos e JOIN usuarios u ON u.id = e.conta GROUP BY u.roles, e.operacao, e.conta
), ordenado AS (
  SELECT p.*, SUM(recente > 0) OVER grupo ativas,
         ROW_NUMBER() OVER (PARTITION BY papel, operacao ORDER BY recente DESC, conta) posicao
  FROM por_conta p WINDOW grupo AS (PARTITION BY papel, operacao)
)
SELECT COALESCE(papel, 'SEM_PAPEL') papel, operacao, SUM(historico) total_historico, COUNT(*) contas_historico,
       SUM(recente) total_30_dias, MAX(ativas) contas_30_dias,
       MAX(CASE WHEN ativas > 0 AND posicao = ativas + 1 - CEIL(ativas * 0.5) THEN recente END) mediana,
       MAX(CASE WHEN ativas > 0 AND posicao = ativas + 1 - CEIL(ativas * 0.9) THEN recente END) p90,
       MAX(recente) maximo
FROM ordenado GROUP BY papel, operacao ORDER BY 1, 2;

-- 4. Registros sem titular com conta. Ficam fora do relatório 3 e não podem gerar benefício nem cobrança.
SELECT origem, COUNT(*) registros FROM (
  SELECT 'prova_submissao' origem FROM prova_submissao e LEFT JOIN student s ON s.id = e.student_id WHERE s.usuario_id IS NULL
  UNION ALL SELECT 'simulado' FROM simulado e LEFT JOIN student s ON s.id = e.student_id WHERE s.usuario_id IS NULL
  UNION ALL SELECT 'prova' FROM prova e LEFT JOIN student s ON s.id = e.criador_id
    LEFT JOIN usuarios u ON u.id = COALESCE(e.usuario_importador_id, s.usuario_id) WHERE u.id IS NULL
  UNION ALL SELECT 'import_jobs' FROM import_jobs e LEFT JOIN usuarios u ON u.id = e.created_by_user_id WHERE u.id IS NULL
  UNION ALL SELECT 'turma' FROM turma e LEFT JOIN usuarios u ON u.id = e.docente_id WHERE u.id IS NULL
  UNION ALL SELECT 'question' FROM question e LEFT JOIN professors p ON p.id = e.professor_create_id WHERE p.usuario_id IS NULL
) orfaos GROUP BY origem ORDER BY origem;

COMMIT;
