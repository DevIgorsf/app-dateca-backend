# Professores e alunos | O ciclo da avaliação

[Mapa geral](README.md) · [Professor](professores.md) · [Aluno](alunos.md) · [Administração](administracao.md)

**Objetivo.** Manter uma única regra para quem recebe a prova, o que cada pessoa pode fazer e como uma correção chega ao resultado e à revisão.

## C1 · Identidade e autorização

Primeira entrega implementada. Consulte o [guia de identidade acadêmica](../identidade-academica.md) para implantação e auditoria. O acesso a diretórios globais fica restrito à administração até existir uma listagem por turma. As regras comerciais serão tratadas em B1 e B2.

- [x] Mapear usuários a seus perfis acadêmicos por vínculo estável. Há IDs distintos para usuário, professor e aluno. O cadastro usa matrícula como login. Identificar matrículas divergentes, perfis órfãos e duplicidades antes de automatizar benefícios.
- [x] Restringir diretórios gerais e contagens, reduzir a exposição de dados nos rankings e conferir a autoria antes de alterar ou excluir questões avulsas.
- [x] Restringir rascunho e PDF ao titular e validar autorização por URL direta. Relatórios e impressão de provas permanecem no escopo do responsável ou administrador.
- [x] Validar o isolamento entre duas turmas, incluindo consulta por ID, matrícula posterior e dispensa.
- [x] Verificar exportações com os vínculos de C2. Professor acessa suas turmas, aluno acessa os próprios dados e ADMIN tem visão global.
- [x] Unificar entrada de importação no painel docente. Redirecionar a rota antiga após confirmar a retomada de rascunhos e impedir perda de links salvos.
- [ ] Separar permissão acadêmica, condição da conta e benefício contratado. Pagar não concede autoria nem acesso à turma de terceiros.

| Recurso | Professor | Aluno | Administração |
|---|---|---|---|
| Rascunho | Próprio | Próprio quando o fluxo pessoal permitir | Suporte autorizado e registrado |
| Turma | Vínculo docente vigente | A própria matrícula e os dados necessários | Gestão por permissão |
| Prova privada | Responsável pela aplicação | Destinatário autorizado, conforme período | Intervenção com motivo |
| Resultado | Turma própria conforme permissão | Próprio, após regra de liberação | Revisão auditada |
| Fatura e forma de pagamento | Apenas da própria conta | Apenas da própria conta | Equipe financeira com acesso mínimo |

**Aceite.** Uma tentativa de consultar outra turma por ID não revela dados pessoais nem totais restritos. A assinatura paga não altera o resultado desse teste.

## C2 · Turmas, convites e atribuição

**Implementado.** Em **Turmas**, crie uma turma e compartilhe o código com os alunos. Em **Minhas turmas**, cada aluno entra com o convite e acompanha suas provas. No painel docente, escolha **Montar prova para a turma**, selecione questões do banco e confira a lista antes de publicar. A importação direta de PDF mantém o fluxo anterior.

Cada aplicação privada tem uma tentativa por aluno. O encerramento é opcional. Quando definido, o sistema verifica a cada 30 minutos, no último dia em Brasília, quem ainda precisa entregar. A saída da turma ou o arquivamento preserva as convocações feitas. O professor pode dispensar quem ainda não iniciou em uma aplicação aberta ou agendada de turma ativa.

- [x] Criar turma com responsável, período, disciplina e situação. Convite revogável e com validade. Matrícula única por turma e aluno, com histórico de entrada e saída.
- [x] Registrar uma aplicação com versão da prova, turma, janela, duração, política de gabarito e tentativas. Congelar os destinatários na publicação. Permitir incluir aluno posteriormente com registro de data e responsável.
- [x] Exibir a prévia de destinatários ao professor. Avisar o aluno na publicação e antes do prazo sem duplicar mensagens em reprocessamentos.
- [x] Separar situações de convocado, iniciado, entregue, enviado automaticamente, dispensado e ausente. Ausência só após o término. Uma resposta em branco dentro de uma entrega não é ausência.
- [x] Definir adesão como entregas únicas divididas pelos destinatários elegíveis, excluindo dispensas. Exibir o denominador e não calcular percentual sobre lista vazia.

**Exemplo de aceite.** De 30 convocados, dois foram dispensados e 25 entregaram. Ao encerrar, o painel mostra 25 de 28, três ausências e duas dispensas. Um aluno novo não entra retroativamente sem inclusão explícita.

## C3 · Correção, contestação e revisão

**Implementado para questões de prova.** Em **Questões → Central de correções**, o responsável ou administrador escolhe a decisão e confere a simulação por aplicação. O aluno recebe um aviso e acessa **Correções**. O painel docente registra o resultado em **Histórico de decisões**. O [contrato de revisão](../banco-editorial-api.md) detalha os efeitos de cada opção.

- [x] Associar o relato à questão, versão e aplicação pertinentes. Diferenciar problema apenas textual de mudança que afeta a nota. Manter o parecer interno separado da comunicação ao aluno.
- [x] Propor correção, simular efeito por aplicação e revisar antes de publicar. Oferecer correção futura ou recálculo autorizado. Registrar nota anterior, nova nota, motivo, aprovador, data e população atingida.
- [x] Quando houver recálculo, atualizar resultado, ranking, desempenho e caderno uma única vez por revisão. Manter tentativa original e respeitar a liberação do gabarito.
- [x] Comunicar o resultado da análise ao aluno e ao professor. Disponibilizar histórico de alterações sem identificar outros alunos.

**Aceite.** Uma questão anulada após 20 entregas permite simular o impacto antes da decisão. Reprocessar a mesma decisão não duplica pontos, conquistas ou notificações.

## C4 · Taxonomia e evolução coerentes

**Implementado.** Em **Taxonomia**, o administrador organiza nomes e confere o impacto das mesclagens. Em **Desempenho por tópico** e **Minha evolução**, escolha entre os nomes da data da resposta e a taxonomia atual. A leitura histórica é o padrão. Veja os guias de [taxonomia](../banco-editorial-api.md) e [desempenho](../desempenho-api.md).

- [x] Criar identificadores estáveis para disciplina, especialidade e assunto, com nomes alternativos e ferramenta de mesclagem. Preservar o texto original das provas importadas.
- [x] Definir precedência para novas respostas. Usar classificação editorial aprovada, depois tópico da origem, disciplina da prova e por fim “Sem tópico”. Gravar a versão da classificação utilizada.
- [x] Distinguir no relatório o desempenho histórico da leitura recalculada com a taxonomia atual. Não reescrever séries antigas sem prévia e confirmação.
- [x] Alinhar filtros de simulados, questão avulsa, banco, desempenho e caderno. Exibir quais fontes entram em cada indicador.

**Aceite.** Um assunto encontrado na busca editorial também aparece na prática e na evolução quando elegível. A alteração de um rótulo mantém o histórico anterior reproduzível.

## Cenário de regressão entre as aplicações

Criar dois professores, duas turmas e um aluno gratuito em apenas uma delas. Publicar uma prova privada com imagens, janela de tempo e gabarito adiado. Testar autorização, retomada, expiração comercial, envio, correção, relato e publicação de nova versão. Verificar que a outra turma permanece isolada e a tentativa original pode ser consultada.

**Regressão de 20/12/2026.** Passaram os 17 testes selecionados. O cenário de turma cobre isolamento, imagem, salvamento e retomada, prazo, envio, gabarito adiado e revisão da nota. A versão de prova importada é verificada separadamente em ProvaImportadaTest. A aplicação da turma preserva a cópia original. A conta usada não tinha classificação comercial. A expiração e a distinção entre gratuidade e assinatura dependem de B0–B2.
