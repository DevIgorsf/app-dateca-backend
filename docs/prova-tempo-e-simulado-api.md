# Provas com tempo, modo prova e simulados

Complementa `docs/prova-api.md`. Todos os horários de prova são de Brasília (`America/Sao_Paulo`), mesmo com a
JVM em UTC. Instantes de tentativa (`iniciadoEm`, `prazo`, `agora`) vêm em UTC, no formato ISO com `Z`.

## Campos novos da prova

| Campo | Tipo | Regra |
|---|---|---|
| `duracaoMinutos` | inteiro, 1–600, opcional | Tempo de cada aluno, contado a partir de quando ele inicia. `null` = sem limite. |
| `gabaritoAoFinal` | booleano, opcional (padrão `false`) | Modo prova: nota, gabarito e ranking só depois do encerramento. Exige `dataEncerramento` (400 sem ela). |

Aparecem no `ProvaForm` (POST/PUT `/prova`) e em todos os DTOs de prova (`ProvaResumoDTO`, `ProvaDetalheDTO`,
`ProvaAdminDetalheDTO`, `ProvaAlunoDTO`).

O status (`Agendado`, `Ativo`, `Encerrado`) agora é calculado no fuso de Brasília. Uma prova com encerramento
no dia 15 fica ativa até 23:59 do dia 15 em Brasília.

## Tentativa

Cada aluno tem no máximo uma tentativa por prova. A tentativa guarda:

- `iniciadoEm`: quando o aluno abriu ou iniciou a prova.
- `prazo`: `iniciadoEm + duracaoMinutos`, cortado no fim do dia de encerramento. É `null` sem duração.
- O rascunho das respostas.

**Tolerância:** o servidor aceita respostas até `prazo + 30 s`, para cobrir a latência do envio automático do
navegador. Depois disso:

- As respostas enviadas são ignoradas e vale o rascunho salvo no servidor.
- O resultado volta com `envioAutomatico: true`.

Uma tarefa agendada a cada minuto envia as tentativas vencidas de quem fechou o navegador. Abrir a prova ou o
resultado também faz esse envio na hora. A tarefa pode rodar em várias instâncias ao mesmo tempo: o envio
trava a linha da prova e confere se a submissão já existe.

Uma tentativa em andamento já ocupa vaga em `maxParticipantes`.

## Endpoints de prova (aluno logado)

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/prova/{id}/questoes/aluno` | **Sem duração:** devolve as questões e registra o início. **Com duração e ainda não iniciada:** devolve a capa, com `questoes: []`, `totalQuestoes` e `tentativa: null`. |
| POST | `/prova/{id}/iniciar` | Começa o tempo e devolve as questões com `tentativa`. Idempotente: chamar de novo mantém o mesmo prazo. |
| PUT | `/prova/{id}/tentativa/respostas` | Salva o rascunho e substitui o anterior. Corpo: `{ "respostas": [{ "provaQuestaoId", "respostaEscolhida" }] }`. 409 depois do prazo mais a tolerância. |
| POST | `/prova/{id}/responder` | Corrige e grava. A lista de respostas pode vir vazia ou incompleta, e o que falta conta como erro. Prova com duração sem tentativa: 409 "Inicie a prova antes de responder". |
| GET | `/prova/{id}/resultado` | Resultado do próprio aluno. 404 se ele não respondeu; 403 para quem não é aluno. |

Quando o tempo já acabou, `questoes/aluno` e `iniciar` enviam o rascunho e respondem 409 "O tempo acabou". O
front então busca `/resultado`.

**Falha de rede na prova.** O aplicativo salva o rascunho 1,5 s depois da última marcação e ao sair da tela, um
pedido por vez. Se a rede ou o servidor falhar (sem resposta, 408, 429 ou 5xx), tenta de novo em 5, 10, 20, 40 e
depois a cada 60 s. Outras recusas não são repetidas. Um envio que falha não para a contagem do tempo.

### `ProvaTentativaDTO`

```json
{
  "iniciadoEm": "2026-12-16T13:00:00Z",
  "prazo": "2026-12-16T13:30:00Z",
  "agora": "2026-12-16T13:05:12.345Z",
  "toleranciaSegundos": 30,
  "respostas": [{ "provaQuestaoId": "…", "respostaEscolhida": "B" }],
  "rascunhoSalvoEm": "2026-12-16T13:05:10Z"
}
```

O cronômetro deve usar `prazo - agora`, e não o relógio do aluno.

### `ProvaResultadoDTO` (compatível com o formato anterior)

Os campos antigos (`pontuacao`, `totalQuestoes`, `acertos`, `gabarito`) continuam iguais fora do modo prova. Os
campos novos são:

- `gabaritoDisponivel`: no modo prova, `false` antes do encerramento. Nesse caso `pontuacao` e `acertos` vêm
  `null` e `gabarito` vem `[]`.
- `gabaritoLiberadoEm`: data e hora de Brasília, sem fuso, em que o gabarito sai (meia-noite do dia seguinte ao
  encerramento). `null` fora do modo prova.
- `envioAutomatico`.

No modo prova, o ranking (`GET /prova/{id}/ranking` e `rankingDisponivel`) só fica disponível com a prova
encerrada.

## Quiz aleatório

O quiz (`/questao`) deixou de sortear questões de provas com duração ou em modo prova. Antes, ele mostraria as
questões antes do início do tempo, ou o gabarito de uma prova em andamento.

## Simulados de treino

Os simulados não geram submissão de prova, então não entram em ranking, e podem ser refeitos. As respostas
entram em Minha evolução com fonte `SIMULADO`.

**Questões que podem entrar:** todas as questões com gabarito do banco oficial, na versão atual de cada prova e nos
segmentos liberados. O aluno não precisa ter respondido nada antes. A mesma questão em várias provas entra uma vez só.

**Provas em aplicação.** Uma questão fica fora do simulado e do quiz do aluno enquanto estiver em uma destas provas,
mesmo como cópia ou em outra versão:

- prova oficial agendada, com tempo ou em modo prova;
- prova de turma para a qual ele foi convocado;
- prova com tempo ou em modo prova que ele já começou.

Ela volta quando a prova encerra ou, fora do modo prova, quando ele a entrega. Uma prova pública que ele não começou não
retira questões do treino. Se a questão entrar em uma dessas provas depois de o simulado ser montado, a correção vem com
`gabaritoRetido: true`, sem gabarito nem comentário, até a liberação.

**Filtros** (todos opcionais): `disciplina`, `especialidade`, `assunto`, `banca`, `ano` e `situacao`. A banca e o ano são
os informados na importação. `NAO_RESPONDIDAS` são as que o aluno nunca respondeu, em qualquer versão da questão.
`ERRADAS` são aquelas em que a última resposta dele estava errada. Resposta em branco não conta como resposta.

Um simulado de outro aluno responde 404. Quem não é aluno recebe 403.

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/simulado/opcoes` | Recebe os filtros. Devolve `questoesNoBanco`, `questoesDisponiveis` e as opções de cada filtro com contagem, já considerando os outros. |
| POST | `/simulado` | Filtros, `quantidade` (1–100) e `duracaoMinutos?` (1–300). 409 sem questões com esses filtros. |
| GET | `/simulado` | Os 50 mais recentes do aluno. |
| GET | `/simulado/{id}` | Questões e estado. Se o tempo acabou, corrige o rascunho antes de devolver. |
| PUT | `/simulado/{id}/respostas` | Rascunho. 409 depois do prazo mais a tolerância. |
| POST | `/simulado/{id}/finalizar` | Corrige. Depois do prazo mais a tolerância, vale só o rascunho (`envioAutomatico: true`). 409 se já foi finalizado. |
| POST | `/simulado/{id}/refazer` | Cria outro simulado com as mesmas questões e a mesma duração. |

Antes da correção, `correctAnswer`, `correta` e `comment` das questões vêm `null`. Uma questão cuja prova foi
editada ou excluída depois do sorteio some do simulado e fica fora do total.

## Tabelas

- `V7__prova_tempo_e_modo_prova.sql`: colunas `prova.duracao_minutos` e `prova.gabarito_ao_final`, mais as
  tabelas `prova_tentativa` e `prova_tentativa_resposta`. As colunas só são adicionadas quando a tabela `prova`
  já existe. Num banco novo, ela é criada pelo Hibernate depois do Flyway, já com as colunas.
- `V8__create_simulado.sql`: tabelas `simulado` e `simulado_questao`.
- `V30__filtros_do_simulado.sql`: filtros usados na montagem. A coluna `topico` guarda o filtro dos simulados antigos.
- Tarefas agendadas: `dateca.tentativas.job.enabled` (padrão `true`) e `dateca.tentativas.job.intervalo` (padrão
  `PT1M`).
