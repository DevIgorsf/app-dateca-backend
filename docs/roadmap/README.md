# DATECA | Roadmap de produto e operação

**Direção atual.** O [MVP](mvp.md) concentra a plataforma em um banco de questões para residência médica, mantido pela administração. As etapas M1 a M5 têm prioridade sobre a sequência abaixo. Aluno, professor e instituição terão ofertas independentes. Um aluno poderá responder a uma avaliação atribuída sem contratar um plano, mesmo que seu professor seja assinante. Essa última regra é uma recomendação para preservar a atividade acadêmica.

**Prioridade recomendada.** Primeiro permitir que o professor publique para a turma certa e que o aluno encontre a atividade. Em paralelo, identificar o titular de cada conta e calcular os acessos sem restringir ninguém. Cobrar somente depois de validar suspensão, reativação e suporte em ambiente de teste.

**Arquitetura.** A [AR0](arquitetura.md) registra o desenho atual e a direção de evolução. A AR1 protege as dependências Java. A AR2 mapeia módulos, ciclos e contratos. A AR3 separou identidade e suporte, liberando o início de B0. A AR4 separou a tentativa de prova. A AR5 separou importação e banco editorial. A AR6 separou turmas, aprendizado, gamificação e avisos. A AR7 separou Contas e Importação no painel. A AR8 separou Turmas e a prova no aplicativo do aluno. A AR9 manteve os dois aplicativos separados, com testes de contrato comuns. A AR10 levou os testes de navegador e uma jornada completa ao CI e concluiu a revisão das exceções.

## Onde decidir e executar

| Frente | Resultado da primeira entrega | Responsabilidade |
|---|---|---|
| [Professores](professores.md) | Encontrar, administrar e acompanhar as próprias provas | Painel docente |
| [Alunos](alunos.md) | Saber o que fazer hoje e retomar sem perder respostas | Aplicação do aluno |
| [Professores e alunos](compartilhado.md) | Atribuir uma prova a uma turma e fechar o ciclo com correção e revisão | Fluxo acadêmico e API |
| [Administração](administracao.md) | Acompanhar as duas aplicações e explicar por que cada conta tem acesso | Operação, suporte e monitoramento |
| [Especificação transversal de cobrança](cobranca.md) | Vender, limitar, conciliar e reativar separadamente por público | Backend, duas interfaces e administração |

## O que a leitura do código mudou

| Evidência atual | Consequência para o produto |
|---|---|
| O Angular administrativo atende ADMIN e PROFESSOR. A rota de provas publicadas e sua edição exigem ADMIN. O professor recebe um atalho para montar prova. | O professor pode produzir conteúdo, mas depende do administrador para parte da gestão posterior. Dar uma visão própria com autorização por titularidade. |
| O montador publica para todos ou para uma turma com destinatários conferidos. O painel da turma separa entregas, dispensas e ausências. | Integrar as provas recebidas à agenda do aluno e os resultados ao acompanhamento pedagógico. |
| Antes de C1, a listagem de alunos usava findAll com leitura liberada a professores. C1 restringiu o diretório ao administrador. | Antes de ampliar o uso, limitar o diretório e as exportações ao vínculo acadêmico. Verificar também o acesso direto pela API. |
| A aplicação do aluno inclui quiz, criação de provas, simulados filtráveis, revisão espaçada, metas, evolução, amigos e ranking. | Conectar as ferramentas em uma rotina. Não planejar novamente a criação do caderno ou do simulado. |
| O banco, a prática e o caderno usam a classificação atual. Os relatórios oferecem leitura histórica ou atual. | Conferir o impacto antes de mesclar termos e acompanhar questões sem classificação editorial. |
| A entrada antiga de importação continua no cliente sob guarda de perfil. O editor mais recente está no painel. | Escolher o painel como editor principal e validar links antigos antes de retirar manutenção duplicada. |
| D1 acompanha os navegadores e a API. D2 permite bloquear contas, revogar sessões e consultar o histórico administrativo. | A gestão comercial e a trilha de cobrança continuam pendentes. |

## Sequência integrada

Cada linha é uma entrega verificável. A numeração local dos quatro roadmaps evita confundir o trabalho futuro com as primeiras dez fases da importação.

| Ordem | Trabalho com dependências | Condição para avançar |
|---|---|---|
| 1 · Identidade e visibilidade | C1, D1, D2 e B0. Definir titularidade, escopo das listagens, acessos atuais e métricas. P1 e A1 podem começar com os dados existentes. | Casos de acesso cruzado cobertos. Cada conta existente tem destino conhecido ou exceção explícita, sem cobrança. |
| 2 · Valor acadêmico | C2, P2 e A2. Em paralelo, B1 e B2 em simulação. | Professor publica para uma turma privada, aluno retoma a prova, professor distingue ausência de erro. Relatório de diferenças de acesso revisado. |
| 3 · Assinatura em homologação | B3 a B5, D3, P3 e A3. Preços e limites aprovados por público. | Testes dos dois públicos passam inclusive com atraso, eventos repetidos e acesso gratuito. Suporte consegue explicar e corrigir divergências. |
| 4 · Piloto controlado | B6 e D4. Liberar adesão voluntária por público, com botão de pausa e conciliação diária. | Nenhum bloqueio indevido conhecido, nenhum débito duplicado e fila financeira sob controle. |
| 5 · Evolução | C3, C4, P4, A4 e D5. Medir resultados do piloto e ajustar os planos. | Evidência de uso e melhoria em relação à linha de base antes de ampliar limites ou recursos. |

**Indicadores principais.** Professores que conseguem aplicar e corrigir uma prova sem suporte. Alunos que finalizam uma atividade e revisam um erro em até sete dias. Tempo entre confirmação de pagamento e liberação. Contas com acesso divergente. Medir por perfil, aplicação e versão, sem expor nomes nos painéis agregados.

## Escopo e rastreabilidade

Leitura estática em 19/12/2026. Referências locais na branch develop. Não houve medição de produção, entrevistas, validação de preços ou execução de cobranças. Os commits abaixo identificam a linha de base anterior à entrega de C1.

- app-dateca-admin-front em 459cb8e. Consultar src/app/pages/admin/admin-routing.module.ts, dashboard, question, desempenho, importacao/estacao e src/app/shared/sidebar.
- app-dateca-client-front em 42f163d. Consultar src/app/pages/client/client-routing.module.ts, dashboard, responder-prova, simulados, caderno, evolucao e progresso.
- app-dateca-backend em ce9b9a6. [Segurança](../../src/main/java/com/dat/dateca/infra/security/SecurityConfigurations.java), [usuário](../../src/main/java/com/dat/dateca/domain/user/User.java), [montador](../../src/main/java/com/dat/dateca/domain/prova/MontagemProvaService.java), [desempenho](../../src/main/java/com/dat/dateca/domain/desempenho/DesempenhoQuestao.java), [monitoramento](../../monitoring/grafana/dashboards/dateca.json) e [banco editorial](../banco-editorial-api.md).

Os itens futuros são propostas. IA para importação e edição simultânea por equipe permanecem fora desta sequência.
