-- Somente leitura. Execute após V21 com acesso administrativo.
-- Retorna identificadores internos, sem nomes, contatos, senhas ou matrículas.
WITH perfis AS (
  SELECT 'STUDENT' papel, BIN_TO_UUID(id) perfil_id, usuario_id, registration_number FROM student
  UNION ALL
  SELECT 'PROFESSOR', CAST(id AS CHAR), usuario_id, registration_number FROM professors
), pendencias AS (
  SELECT CASE
           WHEN p.usuario_id IS NULL AND p.registration_number IS NULL THEN 'PERFIL_SEM_MATRICULA'
           WHEN p.usuario_id IS NULL THEN 'PERFIL_SEM_VINCULO'
           WHEN u.roles IS NULL OR u.roles <> p.papel THEN 'PAPEL_DIVERGENTE'
           WHEN p.registration_number IS NULL OR u.login IS NULL OR BINARY u.login <> BINARY CAST(p.registration_number AS CHAR)
             THEN 'MATRICULA_DIVERGENTE'
         END motivo, p.papel, p.perfil_id, p.usuario_id
  FROM perfis p LEFT JOIN usuarios u ON u.id = p.usuario_id
  UNION ALL
  SELECT 'CONTA_SEM_PERFIL', u.roles, NULL, u.id FROM usuarios u
  WHERE u.roles IN ('PROFESSOR','STUDENT')
    AND NOT EXISTS (SELECT 1 FROM perfis p WHERE p.usuario_id = u.id AND p.papel = u.roles)
  UNION ALL
  SELECT IF(u.roles IS NULL, 'PAPEL_AUSENTE', 'LOGIN_AUSENTE'), u.roles, NULL, u.id FROM usuarios u
  WHERE u.roles IS NULL OR u.login IS NULL
  UNION ALL
  SELECT 'LOGIN_DUPLICADO', u.roles, NULL, u.id FROM usuarios u
  WHERE EXISTS (SELECT 1 FROM usuarios o WHERE o.login = u.login AND o.id <> u.id)
  UNION ALL
  SELECT 'MATRICULA_DUPLICADA', p.papel, p.perfil_id, p.usuario_id FROM perfis p
  WHERE EXISTS (SELECT 1 FROM perfis outro WHERE outro.papel = p.papel
    AND outro.registration_number = p.registration_number AND outro.perfil_id <> p.perfil_id)
)
SELECT motivo, papel, perfil_id, usuario_id FROM pendencias
WHERE motivo IS NOT NULL ORDER BY motivo, papel, perfil_id, usuario_id;
