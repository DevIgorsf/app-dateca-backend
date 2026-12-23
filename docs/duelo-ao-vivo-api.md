# Duelo ao vivo

Dois amigos respondem as mesmas questões do quiz ao mesmo tempo, no celular. O desafio rápido continua para quem quer
responder quando puder, dentro de 7 dias. O duelo é para agora.

As duas telas consultam `GET /duelos/atual` a cada segundo: não há WebSocket nem SSE. A linha do tempo não fica
gravada. Ela é calculada a partir do aceite e das respostas, então as duas telas chegam sempre ao mesmo estado.

## Como funciona

1. Quem desafia escolhe um amigo com amizade aceita e 5 ou 10 questões. O servidor sorteia questões abertas ao quiz
   para os dois. O amigo recebe o aviso `DUELO_CONVITE`, também no celular se ativou (ver [Notificações](notificacoes-api.md)), e tem **5 minutos** para aceitar.
2. Depois do aceite, há uma contagem de **5 segundos**. Cada questão fica **20 segundos** em pergunta e fecha antes se
   os dois já responderam. O resultado fica à mostra por **5 segundos**, e a próxima começa.
3. Um acerto vale de 1000 a 500 pontos. O aluno perde 25 pontos por segundo desde o início da pergunta, até o mínimo.
   Um erro ou a falta de resposta valem zero. Vence quem somar mais. Pontos iguais dão empate.
4. Na pergunta, cada um vê se o outro já respondeu, mas não se acertou. Os pontos mostrados não contam a questão
   atual. No resultado, aparecem o gabarito e o acerto dos dois.
5. Cada resposta segue pelo quiz: pontua no ranking geral e entra no desempenho, no caderno de erros, na sequência e no
   ranking do mês, como qualquer resposta do quiz.
6. Cada aluno tem um duelo aberto por vez, entre convite e fim. A tabela `duelo_aberto`, com o aluno como chave, garante
   isso mesmo com dois convites ao mesmo tempo.

Quem sai do aplicativo no meio do duelo não trava o outro: as questões seguem pelo tempo, e as que ficarem sem resposta
valem zero.

## Rotas

Todas são de STUDENT e respondem a tela do duelo.

| Pedido | Corpo | Efeito |
|---|---|---|
| `POST /duelos` | `{ "amigo": "...", "questoes": 5 }` | Convida. **403** se não for amigo. **409** se um dos dois já tem duelo aberto. **400** para outro tamanho ou banco sem questões suficientes |
| `GET /duelos/atual` | | O duelo aberto, ou o último terminado há até 10 minutos. **204** sem nenhum |
| `POST /duelos/{id}/aceitar` | | Só quem foi chamado. **409** se o convite expirou ou já foi respondido |
| `POST /duelos/{id}/recusar` | | Só quem foi chamado, enquanto o convite vale |
| `POST /duelos/{id}/cancelar` | | Só quem chamou, enquanto o convite vale |
| `POST /duelos/{id}/responder` | `{ "numero": 1, "alternativa": "B" }` | **409** se a questão `numero` não está mais em pergunta ou se o aluno já respondeu |

Um duelo de outra pessoa responde **404**. `numero` impede que um envio atrasado caia na questão seguinte.

```json
{ "id": "...", "fase": "RESULTADO", "souDesafiante": true,
  "voce": { "id": "...", "nome": "Ana Lima", "pontos": 975, "acertos": 1 },
  "oponente": { "id": "...", "nome": "Bia Souza", "pontos": 0, "acertos": 0 },
  "total": 5, "numero": 1, "restanteMs": 4200,
  "questao": { "id": "...", "statement": "...", "alternativeA": "...", "images": [], "provaTitulo": "...", "numeroQuestao": 12 },
  "minhaResposta": "C", "oponenteRespondeu": true, "gabarito": "C", "acertei": true, "oponenteAcertou": false,
  "resultado": null, "confronto": { "vitorias": 3, "derrotas": 1, "empates": 0 } }
```

- `fase`: `CONVITE`, `CONTAGEM`, `PERGUNTA`, `RESULTADO`, `ENCERRADO`, `RECUSADO`, `CANCELADO` ou `EXPIRADO`.
- `restanteMs`: tempo até a fase mudar, ou até o convite vencer. Nulo quando o duelo acabou. O aplicativo conta o tempo
  entre uma consulta e outra.
- `questao` usa os campos do quiz. Vem na pergunta e no resultado.
- `gabarito`, `acertei` e `oponenteAcertou` só vêm no resultado.
- `resultado` só vem no fim: `VITORIA`, `DERROTA` ou `EMPATE`.
- `confronto` conta os duelos já terminados entre os dois.

## Tabelas (V41)

- `duelo`: os dois alunos, o tamanho, a situação (`CONVIDADO`, `ACEITO`, `RECUSADO` ou `CANCELADO`), o prazo do convite,
  o início da primeira questão e o fim. O convite vencido e o duelo terminado recebem o fim na primeira consulta depois.
- `duelo_questao`: as questões sorteadas, em ordem.
- `duelo_resposta`: chave `(duelo_id, student_id, ordem)`, com a letra, o acerto, os pontos e a hora.
- `duelo_aberto`: o duelo aberto de cada aluno, apagado no fim.
