# Notificações do aluno

As notificações são geradas a partir de eventos de domínio, depois do commit
(`@TransactionalEventListener` em `AvisosDeProvaListener`, de Avaliações, e `SuperacaoSemanalListener`, de
Gamificação). Assim, um rollback não deixa aviso de algo que não
aconteceu, e uma falha ao gerar o aviso só vai para o log, sem desfazer a ação do aluno.

O app consulta a contagem por **polling**: a cada 60 s, e só com a aba visível. Não há WebSocket.

## Endpoints

Todos usam o aluno do token. Quem não é aluno recebe **403**.

| Método | Caminho | Resposta |
|---|---|---|
| GET | `/notificacoes?limite=20` | As mais recentes primeiro. `limite` vai de 1 a 50; o padrão é 20. |
| GET | `/notificacoes/nao-lidas/contagem` | `{ "naoLidas": 3 }` |
| POST | `/notificacoes/{id}/lida` | 204 |
| POST | `/notificacoes/lidas` | 204; marca todas como lidas |

Marcar a notificação de outro aluno, ou um id que não existe, também devolve 204 e não muda nada. A resposta não
revela se o id existe.

```json
{ "id": 42, "tipo": "PROVA_PUBLICADA", "titulo": "Nova prova disponível",
  "mensagem": "Simulado ENEM já pode ser respondida.", "link": "/client/provas/responder/<id>",
  "criadaEm": "2026-12-16T13:02:11Z", "lida": false }
```

O texto já vem pronto do servidor. `link` é uma rota do app do aluno.

## Quando cada aviso é gerado

| Tipo | Evento | Quem recebe | Chave de deduplicação |
|---|---|---|---|
| `PROVA_PUBLICADA` | `ProvaPublicadaEvent`, com a prova já aberta | público da prova | `ABERTA:{prova}` |
| `PROVA_AGENDADA` | `ProvaPublicadaEvent`, com a prova abrindo depois | público da prova | `AGENDADA:{prova}` |
| `PROVA_INICIADA` | `ProvaAberturaJob`, quando a prova agendada abre | público da prova | `ABERTA:{prova}` |
| `AMIGO_SUPEROU_PROVA` | `ProvaRespondidaEvent` | amigos com pontuação menor na prova | `SUPEROU:{aluno}:PROVA:{prova}` |
| `AMIGO_SUPEROU_SEMANA` | `DesempenhoRegistrado` | amigos que o aluno passou nos acertos da semana | `SUPEROU:{aluno}:SEMANA:{2026-W51}` |
| `DUELO_CONVITE` | `POST /duelos` | o amigo chamado para o duelo ao vivo | `duelo:{duelo}` |

**Público da prova (`VisibilidadeProva`):**
- `TODOS` e `GRUPO`: todos os alunos, menos o autor.
- `AMIGOS`: só os amigos do autor com amizade aceita.

**`ProvaPublicadaEvent`** é publicado quando a prova passa a estar publicada:
- criada já publicada;
- rascunho publicado por `POST /prova/{id}/publicar` ou pela edição;
- prova nova importada.

Editar uma prova que já estava publicada não gera aviso.

Uma prova publicada já encerrada não gera aviso.

**Superação na prova:** no modo prova, ninguém é avisado enquanto o ranking não é liberado. O aviso revelaria a
pontuação antes do encerramento. Quem empatou não conta como superado.

**Superação na semana:** os acertos da semana seguem a regra do ranking semanal. Revisões do caderno e provas em
modo prova ainda abertas não contam.

O servidor compara os acertos do aluno antes e depois das respostas novas. Um amigo recebe o aviso quando cumpre
as três condições:
- tem pelo menos um acerto na semana;
- tinha tantos acertos quanto o aluno, ou mais, antes das respostas novas;
- agora tem menos que o aluno.

## Deduplicação e várias instâncias

- `notificacao` tem a chave única `(destinatario_id, chave_dedup)`. A gravação usa `INSERT IGNORE`, então a mesma
  notificação nunca é gravada duas vezes, nem quando duas instâncias gravam ao mesmo tempo. Uma repetição não gera
  erro e não derruba a transação.
- O aviso de prova aberta usa a mesma chave na publicação e no job. Quem já recebeu "nova prova disponível" não
  recebe também "prova aberta".
- O job (`ProvaAberturaJob`, a cada minuto) reivindica cada prova em `prova_abertura_notificada`, que tem
  `prova_id` como chave primária. Só a instância que grava a linha envia os avisos; nas outras, o `INSERT IGNORE`
  grava zero linhas.
- O job só considera provas que abriram na última hora. Assim, o primeiro deploy não avisa de provas antigas.

## Configuração

- `dateca.notificacoes.abertura.job.enabled`: padrão `true`.
- `dateca.notificacoes.abertura.job.intervalo`: padrão `PT1M`.

## Tabelas (V11)

- `notificacao(id, destinatario_id, tipo, titulo, mensagem, link, chave_dedup, criada_em, lida_em)`.
- `prova_abertura_notificada(prova_id PK, notificada_em)`.
