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
| `SIMULADO` | Entrega do simulado | Inclui as respostas em branco. |
| `REVISAO` | Revisão do caderno | Conta como estudo e fica fora da taxa de evolução. |

## Classificação histórica e atual

O salvamento de uma ficha pelo responsável ou administrador aprova os termos para novas respostas. A leitura usa o primeiro campo preenchido entre assunto, especialidade e disciplina da ficha. Na ausência desses campos, usa o tópico da questão original, a disciplina da prova e por último “Sem tópico”. Nenhum desses passos altera o PDF ou a questão original.

A migração V24 preserva as linhas anteriores com versão zero. Novas respostas guardam o nome do tópico, a disciplina, os identificadores editoriais disponíveis e a versão do catálogo. A versão registra a classificação usada, sem congelar a nota de uma entrega que venha a ser corrigida em C3.

As rotas `/desempenho/evolucao` e `/desempenho/turma/topicos` aceitam `atual=true`. Sem esse parâmetro, a consulta usa os rótulos gravados na data da resposta. Na leitura atual, agrupa as mesmas respostas com os termos vigentes. Se a questão já não existe, conserva o tópico gravado. Os dois modos aplicam as mesmas regras de acesso e liberação. Nenhum reescreve as respostas. O caderno e os filtros de simulados usam a classificação atual e preservam as regras de elegibilidade.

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
