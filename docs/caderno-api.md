# Caderno de erros (revisão espaçada)

Endpoints do aluno logado. Para quem não é aluno, a resposta é 403. Um item de outro aluno responde 404.

## Regras

- **O que entra no caderno:** toda resposta errada em prova, quiz ou simulado. Resposta em branco também conta
  como erro.
- **Um item por questão.** A mesma questão importada em várias provas (mesma origem) é um item só. Errar de novo
  em qualquer lugar devolve o item para a caixa 1, mesmo se ele já tinha saído do caderno.
- **Leitner com 4 caixas.** Revisões são marcadas em dias de Brasília:

  | Caixa | Próxima revisão |
  |---|---|
  | 1 | 1 dia |
  | 2 | 3 dias |
  | 3 | 7 dias |
  | 4 | 15 dias |

  Acertar uma revisão passa o item para a caixa seguinte, e o intervalo conta a partir do dia da revisão. Errar
  devolve o item para a caixa 1. Quatro acertos seguidos tiram a questão do caderno.
- **Modo prova:** um erro numa prova ainda não encerrada só aparece no dia em que o gabarito é liberado.
- **Revisões e Minha evolução:** as revisões ficam registradas em `desempenho_questao` com fonte `REVISAO`. Essas
  linhas não entram em Minha evolução.
- **Prova editada ou excluída:** o item passa a mostrar outra cópia da questão com a mesma origem. Se não houver
  nenhuma, o item sai do caderno.

## Endpoints

| Método | Caminho | O que faz |
|---|---|---|
| GET | `/caderno?topico=` | Itens ativos agrupados por tópico, com quantos estão em cada caixa. `topico` é opcional. |
| GET | `/caderno/resumo` | `{ "revisoesHoje": 3 }`, para o contador do painel. |
| GET | `/caderno/revisoes` | Revisões que vencem hoje: `{ total, itens }`. `itens` traz no máximo 50, sem gabarito. |
| POST | `/caderno/{itemId}/revisao` | Corpo `{ "respostaEscolhida": "B" }`. Corrige a resposta e reagenda o item. Responde 409 se o item não vence hoje (por exemplo, se já foi revisado) e 400 para uma alternativa inexistente. |

Resposta de `POST /caderno/{itemId}/revisao`:

```json
{
  "correta": true,
  "correctAnswer": "B",
  "comment": "…",
  "caixa": 2,
  "acertosSeguidos": 1,
  "proximaRevisao": "2026-12-19",
  "concluida": false,
  "restantesHoje": 4
}
```

## Tabela e backfill

- A migration `V9__create_caderno_item.sql` cria a tabela `caderno_item`.
- O backfill `backfill-caderno-erros-v1` roda uma vez, depois do backfill de desempenho. Para cada aluno e
  questão, ele olha a resposta mais recente: se foi um erro, a questão entra no caderno. Pode ser desligado com
  `dateca.caderno.backfill.enabled=false`.
