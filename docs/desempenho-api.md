# API de Desempenho — guia de consumo

Taxa de acerto por tópico ao longo do tempo. O aluno vê a própria evolução; professores e administradores
veem a da turma. As duas visões usam a mesma consulta (`DesempenhoConsultaService.evolucao`), só com filtros
diferentes.

Mesma autenticação e formato de erro (`StandardError`) da [API de Provas](prova-api.md).

## De onde vêm os dados

Cada questão respondida grava uma linha em `desempenho_questao`:

| Fonte | Quando | Observação |
|---|---|---|
| `PROVA` | `POST /prova/{id}/responder` | Uma linha por questão da prova; questão em branco conta como erro. |
| `QUIZ` | `POST /questao/answerQuestion/{id}` do quiz aleatório, com questão de prova | Só respostas de alunos. Questões avulsas (sem prova) não entram. |
| `SIMULADO`, `REVISAO` | Fases seguintes | `REVISAO` não entra na evolução, para não inflar a taxa. |

**Tópico** de cada questão: o tópico da questão importada (`ExamQuestion.topic`); senão a disciplina da
prova; senão `"Sem tópico"`. O tópico é copiado na hora da resposta, então editar a prova depois não muda as
estatísticas.

**Semanas** começam na segunda-feira e o dia da resposta é contado no fuso `America/Sao_Paulo`.

As submissões anteriores ao recurso são preenchidas uma única vez na subida da aplicação
(`DesempenhoBackfill`; desligue com `dateca.desempenho.backfill.enabled=false`). Submissões de provas editadas
depois da resposta são ignoradas, porque a edição recria as questões com ids novos. Respostas antigas do quiz
não têm aluno nem data e não entram.

## Endpoints

### `GET /desempenho/evolucao?semanas=12` — aluno

Evolução do aluno logado (o aluno vem do token, nunca da requisição). `semanas` é opcional, de 1 a 52,
padrão 12. Responde `403` para quem não é aluno e `400` para `semanas` fora do intervalo.

### `GET /desempenho/turma/topicos?semanas=12&provaId=&disciplina=` — professor e admin

Mesma resposta, somando todos os alunos. `ADMIN` vê todas as provas; `PROFESSOR` só as que importou
(`Prova.usuarioImportadorId`). `provaId` de uma prova fora desse escopo responde `403`. Alunos recebem `403`.

### `GET /desempenho/turma/provas` — professor e admin

Provas publicadas que podem ser usadas no filtro `provaId`: `[{ id, titulo, disciplina }]`.

## Resposta (`EvolucaoDTO`)

```json
{
  "semanaInicial": "2026-09-28",
  "semanaFinal": "2026-12-14",
  "totais": { "respondidas": 51, "acertos": 35, "taxa": 0.6863 },
  "topicos": [
    {
      "topico": "Álgebra",
      "total": 10,
      "acertos": 4,
      "taxa": 0.4,
      "alunos": 1,
      "tendencia": "CAINDO",
      "variacao": -0.25,
      "semanas": [
        { "inicio": "2026-09-28", "total": 5, "acertos": 3, "taxa": 0.6 },
        { "inicio": "2026-10-05", "total": 0, "acertos": 0, "taxa": null }
      ]
    }
  ],
  "pontosFracos": [
    { "topico": "Álgebra", "total": 10, "taxa": 0.4, "tendencia": "CAINDO" }
  ]
}
```

- Taxas vão de 0 a 1, com 4 casas; são `null` quando não há respostas.
- `semanas` sempre tem uma entrada por semana do período, mesmo sem respostas.
- `topicos` vem do maior para o menor volume de respostas.
- `alunos`: alunos distintos que responderam o tópico (sempre 1 na visão do aluno).
- `tendencia`: compara a taxa das últimas 4 semanas com a das 4 anteriores (metade do período, se ele tiver
  menos de 8 semanas). Exige 5 respostas em cada janela; senão é `INSUFICIENTE` e `variacao` é `null`.
  Variação abaixo de 5 pontos percentuais é `ESTAVEL`.
- `pontosFracos`: até 5 tópicos com pelo menos 5 respostas e taxa abaixo de 70%, do pior para o melhor.

## Interfaces TypeScript

```ts
export type Tendencia = 'SUBINDO' | 'ESTAVEL' | 'CAINDO' | 'INSUFICIENTE';

export interface Evolucao {
  semanaInicial: string;
  semanaFinal: string;
  totais: { respondidas: number; acertos: number; taxa: number | null };
  topicos: {
    topico: string; total: number; acertos: number; taxa: number | null; alunos: number;
    tendencia: Tendencia; variacao: number | null;
    semanas: { inicio: string; total: number; acertos: number; taxa: number | null }[];
  }[];
  pontosFracos: { topico: string; total: number; taxa: number; tendencia: Tendencia }[];
}
```
