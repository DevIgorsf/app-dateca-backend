# Contextos e propriedade dos dados

[Arquitetura](README.md) · [Convenções](convencoes.md) · [Módulos e dependências](modulos.md)

O mapa define limites de responsabilidade. Cada linha identifica o dono da escrita no modelo de destino. O [mapa de módulos](modulos.md) associa cada pacote a um módulo e separa Comunicação de Avisos e Operação de Suporte. Os pacotes atuais ainda compartilham consultas, entidades e transações. A coluna de contratos descreve exemplos para a migração.

| Contexto de destino | Origem atual | Dados e decisões sob sua responsabilidade | Contrato de saída ou consulta |
|---|---|---|---|
| Identidade e acesso | domain/user, infra/security | Conta, papel, bloqueio administrativo, sessão e convite | Consultar identidade, bloquear, revogar sessões |
| Acadêmico | academico, domain/student, professor, course | Perfil, matrícula, disciplina, turma e destinatários | Conferir vínculo e listar destinatários elegíveis |
| Banco de questões | domain/question | Conteúdo editorial, alternativas, correção e taxonomia | Obter questão e classificação na versão solicitada |
| Importação | importacao | Arquivo, processamento e rascunho revisável | Solicitar publicação com conteúdo validado |
| Avaliações | exam, domain/prova, domain/simulado | Publicação versionada, aplicação, tentativa, respostas, nota e liberação de gabarito | Iniciar, salvar, enviar, liberar resultado e emitir eventos |
| Aprendizado | domain/desempenho, domain/caderno | Evolução histórica e revisão | Consultar desempenho e próximas revisões |
| Gamificação | domain/gamificacao, domain/ranking | Pontos e classificação | Consultar pontuação e ranking |
| Social | domain/friendship | Convites de amizade, vínculos e bloqueios sociais | Verificar relação entre perfis |
| Comunicação | domain/notificacao, domain/email | Entrega de mensagens e avisos | Solicitar entrega e consultar resultado |
| Operação e suporte | operacao, suporte | Sinais, sondas e atendimento administrativo | Consultar diagnóstico e solicitar ação ao dono da conta |
| Auditoria | suporte_historico e logs da API | Evidência de ações e correlação | Registrar transição e consultar histórico autorizado |
| Assinaturas · futura | [B0–B2](../roadmap/cobranca.md) | Catálogo por público, adesão, vigência e cancelamento | Consultar período contratado |
| Cobrança · futura | B3–B4 | Fatura, pagamento, estorno e conciliação | Informar liquidação verificada e período coberto |
| Benefícios · futuro | B1–B2 e B4 | Direitos comerciais, limites, gratuidade e cortesias | Explicar acesso por titular, público, recurso e instante |

## Linguagem de negócio

- **Conta** identifica quem autentica. **Perfil** representa o aluno ou professor. O vínculo explícito usa `usuario_id`. Não inferir titularidade por nome ou e-mail. Ver [identidade acadêmica](../identidade-academica.md).
- **Rascunho de importação** é editável. **Publicação** fixa uma versão do conteúdo. **Aplicação** disponibiliza uma avaliação a destinatários dentro de uma janela. **Tentativa** registra o trabalho de um aluno. **Submissão** registra o envio final. A liberação do gabarito pode ocorrer depois do envio.
- **Bloqueio administrativo** restringe a conta. **Suspensão comercial** limita benefícios. **Bloqueio social** altera a relação entre perfis. Cada decisão tem autor, regra e duração próprios.

## Fluxo alvo da avaliação

~~~mermaid
flowchart LR
    I[Importação] -->|Solicita publicação| V[Avaliações]
    V -->|Consulta versão editorial| Q[Banco de questões]
    V -->|Confere turma e matrícula| T[Acadêmico]
    V -->|ProvaRespondidaEvent| A[Aprendizado]
    A -->|DesempenhoRegistrado| G[Gamificação]
    V -->|Evento após confirmação| C[Comunicação]
~~~

As setas mostram pedidos ou entrega de fatos. O diagrama não representa imports Java. O caso de uso de aplicação confere o vínculo em Acadêmico e encaminha identificadores à avaliação. Uma edição posterior preserva o conteúdo e a nota da submissão anterior.

Hoje [ProvaRespondidaEvent](../../src/main/java/com/dat/dateca/avaliacoes/contracts/ProvaRespondidaEvent.java) transporta identificadores. Desempenho, caderno e gamificação têm listeners síncronos. Notificações usam listeners transacionais. Preservar essas garantias ao extrair casos de uso. Um listener local após o commit pode perder a entrega em caso de queda. Para entrega externa obrigatória, registrar a pendência na transação e reprocessar com uma chave idempotente.

## Primeiro corte de migração em AR3

~~~mermaid
sequenceDiagram
    actor Admin
    participant HTTP as API de suporte
    participant UC as BloquearConta
    participant Conta as Identidade
    participant Audit as Auditoria
    Admin->>HTTP: Confirmar alvo, motivo e revisão
    HTTP->>UC: Comando e autor autenticado
    UC->>Conta: Carregar com controle de concorrência
    Conta-->>UC: Estado e revisão
    UC->>UC: Conferir permissão, vínculo e revisão
    UC->>Conta: Bloquear e invalidar sessões
    UC->>Audit: Registrar antes, depois, autor e correlação
    UC-->>HTTP: Ficha após confirmação da transação
    HTTP-->>Admin: Estado atualizado
~~~

Preservar o contrato de [Contas e suporte](../suporte.md). Negar alteração de ADMIN, ação sem confirmação ou motivo insuficiente. Em caso de revisão desatualizada ou vínculo inconsistente, interromper antes da alteração. Se o registro de auditoria falhar, reverter o bloqueio. Desbloquear jamais restaura tokens anteriores. Não confundir o comando de bloqueio com o pedido de envio de e-mail.
