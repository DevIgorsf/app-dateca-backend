# Revisão atribuída

Etapa G4 do [MVP](roadmap/mvp.md#gamificação-e-professor). No relatório de uma prova aplicada à turma, o professor vê
os tópicos mais errados e, com um clique, manda questões do banco sobre um tópico só para quem errou.

As rotas são de ADMIN e PROFESSOR, como as demais da turma. A turma precisa ser do docente, e a prova precisa ter sido
aplicada a ela. Os erros vão para `403`.

## Tópicos da prova: `GET /turmas/{id}/aplicacoes/{prova}/topicos`

```json
{ "prova": "…", "titulo": "Avaliação de clínica", "entregas": 18,
  "topicos": [ { "topico": "Cardiologia", "questoes": 4, "respostas": 72, "erros": 43, "taxaErro": 59.7,
                 "alunos": 15, "disponiveis": 40 } ] }
```

- O tópico é o mesmo do desempenho da turma (`tax_questao.topico`). As questões anuladas e as "Sem tópico" ficam
  de fora.
- `respostas` e `erros` contam cada questão do tópico em cada entrega. Uma questão em branco numa entrega conta como
  erro. Quem não entregou não conta.
- `alunos` conta quem errou ao menos uma questão do tópico e continua matriculado.
- `disponiveis` conta as outras questões do tópico no banco liberado, uma por questão de origem e sem as que já estão
  na prova.
- A lista vem do maior para o menor `taxaErro`, depois por erros e por nome.

## Mandar a revisão: `POST /turmas/{id}/aplicacoes/{prova}/revisao`

Corpo: `{ "topico": "Cardiologia", "questoes": 10 }`. `questoes` aceita 5 ou 10, e o padrão é 10. A resposta, com
**201**:

```json
{ "id": "…", "titulo": "Revisão · Cardiologia", "questoes": 10, "alunos": 15 }
```

- O servidor sorteia as questões entre as `disponiveis`. Com menos do que o pedido, usa as que houver.
- A revisão é uma nova aplicação da turma: sem cronômetro, com gabarito na entrega e uma semana para responder. Ela
  aparece na turma com as outras provas, inclusive na planilha.
- Só quem errou é convocado e recebe o aviso de nova avaliação. O professor pode incluir outro aluno da turma depois,
  como em qualquer aplicação.
- Responde **400** para um tamanho fora de 5 e 10, para um tópico que não está na prova, quando ninguém errou e quando
  o banco não tem outras questões do tópico. A turma precisa estar ativa.

Não há tabela nova: a revisão usa `prova`, `turma_aplicacao` e `turma_convocacao`.
