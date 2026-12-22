# Aula ao vivo e planilha da turma

O professor conduz a aula pelo painel e projeta a tela. Os alunos respondem pelo aplicativo. As duas telas consultam a
API a cada dois segundos: não há WebSocket nem SSE.

## Como funciona

1. A aula usa uma prova já aplicada à turma, sem cronômetro e sem modo prova. Uma aplicação agendada também serve: assim
   os alunos não veem as questões antes da aula.
2. Cada questão tem duas fases. Na **pergunta**, os convocados respondem uma vez. No **resultado**, aparecem o gabarito,
   as marcações de cada alternativa e o placar.
3. Um acerto vale de 1000 a 500 pontos. O aluno perde 10 pontos por segundo desde o início da pergunta, até o mínimo.
   Um erro vale zero.
4. Ao **encerrar**, as respostas de cada aluno viram a entrega dele na prova (`TentativasProva.registrarAoVivo`). A
   entrega passa pelo mesmo caminho de uma entrega comum: relatório da turma, desempenho, caderno de erros e conquistas.
   Questões sem resposta ficam em branco.
5. Quem já tinha entregado a prova, quem não respondeu nenhuma questão e quem foi dispensado não recebem entrega. Quem
   não participou continua com a prova pendente e pode respondê-la enquanto a aplicação estiver aberta.

Cada turma tem uma aula aberta por vez. A coluna gerada `turma_aberta`, com chave única, garante isso.

As alternativas aparecem na ordem original, a mesma para todos, porque a tela é projetada. Na gravação, as letras são
convertidas para a ordem embaralhada de cada aluno (`CorrecaoProva.exibidas`) quando a prova embaralha.

Quem saiu dos rankings não aparece no placar projetado. No próprio celular, continua vendo a sua posição.

## Professor: `/turmas/{id}/ao-vivo`

Rotas de ADMIN e PROFESSOR. A turma precisa ser do docente.

| Pedido | Corpo | Efeito |
|---|---|---|
| `GET` | | A aula aberta, ou **204** sem aula |
| `POST` | `{ "prova": "..." }` | Começa na primeira questão. **409** se a turma já tem aula aberta ou a aplicação encerrou. **400** para prova com cronômetro ou modo prova. **403** se a prova não foi aplicada à turma |
| `POST /revelar` | `{ "numero": 1 }` | Mostra o resultado da questão `numero` |
| `POST /proxima` | `{ "numero": 1 }` | Passa da questão `numero`, já revelada, para a seguinte. **409** na última |
| `POST /encerrar` | | Encerra e grava as entregas. A resposta traz `registradas` |

`numero` torna os comandos idempotentes. Um clique repetido, ou duas abas abertas, não pulam questões: o pedido só vale
se `numero` ainda for a questão atual.

```json
{ "id": "...", "titulo": "Revisão de cardiologia", "turma": "Turma A", "numero": 1, "total": 10,
  "fase": "RESULTADO", "faseDesde": "2026-12-22T10:02:11", "responderam": 18, "convocados": 25, "gabarito": "C",
  "questao": { "id": "...", "numero": 1, "enunciado": "...", "imagens": [],
               "alternativas": [ { "letra": "A", "texto": "...", "imagens": [], "marcacoes": 3, "correta": false } ] },
  "placar": [ { "posicao": 1, "nome": "Ana", "pontos": 940, "acertos": 1, "voce": false } ],
  "registradas": null }
```

Na pergunta, `gabarito`, `marcacoes` e `correta` vêm nulos e `placar` vem vazio. O placar do professor traz até 10
alunos.

## Aluno: `/ao-vivo`

Rotas de STUDENT.

- `GET /ao-vivo` traz a aula mais recente das turmas do aluno, se ele estiver convocado. Sem aula, responde **204**. Uma
  aula encerrada continua aparecendo por 15 minutos, com o placar final.
- `POST /ao-vivo/{aula}/responder` com `{ "questao": "...", "alternativa": "B" }` registra a resposta. Responde **409** se
  a questão já saiu da pergunta ou se o aluno já respondeu.

```json
{ "id": "...", "titulo": "...", "turma": "Turma A", "numero": 1, "total": 10, "fase": "RESULTADO",
  "questao": { "...": "..." }, "minhaResposta": "B", "gabarito": "C", "acertou": false, "meusPontos": 1830,
  "minhaPosicao": 4, "placar": [ { "posicao": 1, "nome": "Ana", "pontos": 2740, "acertos": 3, "voce": false } ] }
```

O aluno não recebe as marcações das alternativas. O placar dele traz até 5 alunos, e `minhaPosicao` vale mesmo fora
deles.

## Planilha da turma: `GET /turmas/{id}/planilha`

CSV para abrir direto no Excel em português: UTF-8 com BOM, ponto e vírgula e quebra de linha CRLF. O nome do arquivo
vem em `Content-Disposition`, exposto ao navegador pelo CORS.

- Uma linha por aluno da turma ou convocado em alguma prova, em ordem de nome.
- Uma coluna por prova aplicada, da mais antiga para a mais recente. A célula traz "7 de 10" para quem entregou, porque
  "7/10" viraria data na planilha. Para os demais, traz a situação: Pendente, Iniciada, Ausente, Dispensado ou Não
  convocado.
- No fim da linha: entregas, acertos, questões entregues e aproveitamento em porcentagem.

Um texto que começa com `=`, `+`, `-` ou `@` recebe um apóstrofo na frente. Assim a planilha não o executa como fórmula.

## Tabelas (V38)

- `aula_ao_vivo`: turma, prova, docente, questão atual, fase, início da fase e encerramento.
- `aula_ao_vivo_resposta`: chave `(aula_id, student_id, prova_questao_id)`, com a letra original, o acerto e os pontos.
