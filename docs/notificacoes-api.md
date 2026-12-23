# Notificações (módulo Avisos)

Avisos para o aluno no aplicativo e para professor, gestor e administração no painel. O módulo `avisos` segue as
camadas dos outros contextos:

| Camada | O que tem |
|---|---|
| `avisos/domain` | `Categoria` (público, se é opcional, se vai ao celular), `Destinatario` (aluno ou conta do painel), `Notificacao` e `Notificacao.Nova`, `Preferencias`, `InscricaoPush`, `Retencao`, `MensagemPush`. Sem Spring nem banco. |
| `avisos/application` | Casos de uso: `EntregaDeAvisos` (implementa o contrato `EnvioAvisos`), `CaixaDeAvisos`, `PreferenciasDeAvisos`, `AvisosNoCelular`, `LimpezaDeAvisos`, `Destinatarios`. Portas: `RegistroNotificacoes`, `RegistroPreferencias`, `RegistroInscricoes`, `EntregaPush`. |
| `avisos/infrastructure` | SQL das portas, `WebPushVapid` e `CifraWebPush` (Web Push), `AvisosJobs`. |
| `avisos/api` | `CaixaDeAvisosController`, `PreferenciasController`, `PushController`, `ErrosDeAvisos`. |
| `avisos/contracts` | `EnvioAvisos`, `Aviso`, `CategoriaAviso`, `DestinatarioDaConta`, usados pelos outros módulos. |

Os outros módulos pedem o aviso com texto, link, chave e destinatários prontos. Avisos confere o público da
categoria, pula quem a silenciou e grava na transação de quem pediu: um rollback desfaz o aviso. Os avisos que
dependem de outra ação já confirmada rodam depois do commit (`AvisosDeProvaListener`, `SuperacaoSemanalListener`).

Os fronts consultam a contagem por **polling**: a cada 60 s, e só com a aba visível. Não há WebSocket.

## Endpoints

A caixa é a de quem fez a requisição: o aluno lê a do perfil acadêmico; professor, gestor e administração, a da
própria conta.

| Método | Caminho | Quem | Resposta |
|---|---|---|---|
| GET | `/notificacoes?limite=20` | todos | As mais recentes primeiro. `limite` vai de 1 a 50; o padrão é 20. |
| GET | `/notificacoes/nao-lidas/contagem` | todos | `{ "naoLidas": 3 }` |
| POST | `/notificacoes/{id}/lida` | todos | 204 |
| POST | `/notificacoes/lidas` | todos | 204; marca todas como lidas |
| GET | `/notificacoes/preferencias` | todos | Categorias do público da conta, com a escolha atual |
| PUT | `/notificacoes/preferencias/{categoria}` | todos | `{ "ligada": false }`; devolve a lista. 400 para obrigatória ou de outro público |
| GET | `/notificacoes/push/chave` | aluno | `{ "chave": "<VAPID público>" }`, ou `null` sem push configurado |
| POST | `/notificacoes/push/inscricoes` | aluno | Corpo de `PushSubscription.toJSON()`; 204 |
| POST | `/notificacoes/push/inscricoes/cancelar` | aluno | `{ "endpoint": "..." }`; 204 |

Marcar a notificação de outra caixa, ou um id que não existe, também devolve 204 e não muda nada. A resposta não
revela se o id existe. Aluno sem perfil acadêmico recebe 403.

```json
{ "id": 42, "tipo": "PROVA_PUBLICADA", "titulo": "Nova prova disponível",
  "mensagem": "Simulado ENEM já pode ser respondida.", "link": "/client/provas/responder/<id>",
  "criadaEm": "2026-12-16T13:02:11Z", "lida": false }
```

```json
[{ "categoria": "DUELO_CONVITE", "rotulo": "Convite para duelo ao vivo", "ligada": true, "opcional": true,
   "celular": true }]
```

O texto já vem pronto do servidor. `link` é uma rota do app que recebe: `/client/...` no aluno, `/admin/...` no
painel. O painel só segue links que começam com `/admin`.

## Quando cada aviso é gerado

### Aluno

| Tipo | Evento | Quem recebe | Chave | Opcional | Celular |
|---|---|---|---|---|---|
| `PROVA_PUBLICADA` | `ProvaPublicadaEvent`, com a prova já aberta | público da prova | `ABERTA:{prova}` | sim | não |
| `PROVA_AGENDADA` | `ProvaPublicadaEvent`, com a prova abrindo depois | público da prova | `AGENDADA:{prova}` | sim | não |
| `PROVA_INICIADA` | `ProvaAberturaJob`, quando a prova agendada abre | público da prova | `ABERTA:{prova}` | sim | não |
| `PROVA_PRAZO` | convocação e `LembretePrazoJob` | convocados da turma | `PRAZO:{prova}` | **não** | **sim** |
| `REVISAO_PUBLICADA` | revisão da aplicação | alunos da aplicação | por revisão | **não** | não |
| `AMIGO_SUPEROU_PROVA` | `ProvaRespondidaEvent` | amigos com pontuação menor na prova | `SUPEROU:{aluno}:PROVA:{prova}` | sim | não |
| `AMIGO_SUPEROU_SEMANA` | `DesempenhoRegistrado` | amigos que o aluno passou nos acertos da semana | `SUPEROU:{aluno}:SEMANA:{2026-W51}` | sim | não |
| `PROVA_RETIRADA` | denúncia aceita | quem respondeu a prova | por prova | **não** | não |
| `DUELO_CONVITE` | `POST /duelos` | o amigo chamado para o duelo ao vivo | `duelo:{duelo}` | sim | **sim** |
| `GRUPO_MEMBROS` | `POST /acessos/me/grupo/entrar` e `/sair` | o titular do grupo do plano | `GRUPO:{titular}:ENTROU\|SAIU:{conta}:{instante}` | sim | não |
| `GRUPO_REMOVIDO` | `DELETE /acessos/me/grupo/membros/{conta}` | quem o titular tirou do grupo | `GRUPO:{titular}:REMOVEU:{conta}:{instante}` | não | não |

### Painel

| Tipo | Evento | Quem recebe | Chave | Opcional |
|---|---|---|---|---|
| `ALUNO_ENTROU_NA_TURMA` | aluno entra pelo convite (`GestaoDeTurmas.entrar`) | professor dono da turma | `TURMA:{turma}:ENTROU:{aluno}` | sim |
| `RESPOSTAS_NA_APLICACAO` | `ProvaRespondidaEvent` numa prova de turma | professores das turmas da aplicação | `RESPOSTAS:{prova}:{dia}`: um por prova e dia | sim |
| `DENUNCIA_DE_PROVA` | aluno denuncia uma prova | toda a administração | `DENUNCIA:{prova}:{dia}` | **não** |
| `FACULDADE_SUGERIDA` | aluno sugere faculdade nova (o mesmo nome não avisa de novo) | toda a administração | `FACULDADE:{id}` | sim |
| `CONVITE_ACEITO` | pessoa aceita o convite da instituição | os outros gestores da instituição | `CONVITE:{convite}:ACEITO` | sim |

A administração inteira vem de `identidade.contracts.ContasPorPapel`.

**Público da prova (`VisibilidadeProva`):**
- `TODOS` e `GRUPO`: todos os alunos, menos o autor.
- `AMIGOS` e provas de alunos: só os amigos do autor com amizade aceita.
- `TURMA`: os convocados.

**`ProvaPublicadaEvent`** é publicado quando a prova passa a estar publicada: criada já publicada, rascunho
publicado por `POST /prova/{id}/publicar` ou pela edição, ou prova nova importada. Editar uma prova que já estava
publicada não gera aviso. Uma prova publicada já encerrada não gera aviso.

**Superação na prova:** no modo prova, ninguém é avisado enquanto o ranking não é liberado. O aviso revelaria a
pontuação antes do encerramento. Quem empatou não conta como superado.

**Superação na semana:** os acertos da semana seguem a regra do ranking semanal. Um amigo recebe o aviso quando
tem pelo menos um acerto na semana, tinha tantos acertos quanto o aluno, ou mais, antes das respostas novas, e agora
tem menos que o aluno.

## Preferências

Sem escolha, a pessoa recebe tudo do seu público. `aviso_silenciado` guarda uma linha por categoria desligada. As
obrigatórias avisam de algo com prazo ou que pede uma ação e não podem ser desligadas. A escolha vale para a central e
para o celular. No envio a todos os alunos, o filtro está na mesma instrução `INSERT ... SELECT`.

## Celular (Web Push)

Sem serviço pago: o servidor fala direto com o serviço de push do navegador (Google, Mozilla, Apple, Microsoft),
assinando com VAPID (RFC 8292) e cifrando o conteúdo (RFC 8291, `aes128gcm`) só com a criptografia do JDK.

1. O app do aluno registra `sw-push.js` na raiz, pede a permissão e envia a inscrição (`POST /notificacoes/push/inscricoes`).
   Só são aceitos endereços `https` dos serviços conhecidos (`InscricaoPush.SERVICOS`): a API nunca chama um endereço
   qualquer. Cada aluno mantém até 5 aparelhos; o mais antigo sai.
2. A notificação das categorias de celular é gravada com `push_pendente = true`, na mesma transação do aviso.
3. `AvisosJobs` (a cada 5 s) tira da fila até 50 linhas por vez com `FOR UPDATE SKIP LOCKED` e envia fora da
   transação. Com várias instâncias, cada linha sai por uma só. Pendências com mais de 10 minutos saem sem envio.
4. Resposta 404 ou 410 do serviço apaga a inscrição. Outras falhas ficam no log; o aviso continua na central.
5. No aparelho, o service worker mostra a notificação; o toque abre o `link` do aviso.

Sair da conta pelo menu cancela a inscrição no navegador; o servidor a apaga no próximo envio, com a resposta 410. Sem chaves VAPID, o push fica desligado: `chave` volta
`null`, o app não oferece a opção e nada entra na fila.

### Chaves VAPID

Gere um par P-256 uma vez por ambiente e guarde como segredo, fora do repositório:

```sh
npx web-push generate-vapid-keys
```

| Variável | Valor |
|---|---|
| `DATECA_VAPID_PUBLIC` | chave pública, base64url (65 bytes) |
| `DATECA_VAPID_PRIVATE` | chave privada, base64url (32 bytes) |
| `DATECA_VAPID_SUBJECT` | contato do remetente para os serviços de push: `mailto:` ou URL `https`. Padrão: `DATECA_CLIENT_URL`. |

Um par que não confere desliga o push e fica no log. Trocar as chaves invalida as inscrições existentes: os alunos
ativam de novo no perfil.

## Retenção

`AvisosJobs` apaga a cada 6 horas as notificações lidas com mais de 90 dias e as não lidas com mais de 180
(`Retencao`). A limpeza é idempotente e pode rodar em várias instâncias.

## Deduplicação e várias instâncias

- `notificacao` tem as chaves únicas `(destinatario_id, chave_dedup)` e `(conta_id, chave_dedup)`. A gravação usa
  `INSERT IGNORE`: a mesma notificação nunca é gravada duas vezes na mesma caixa, nem quando duas instâncias gravam
  ao mesmo tempo, e a repetição não derruba a transação.
- O aviso de prova aberta usa a mesma chave na publicação e no job. Quem já recebeu "nova prova disponível" não
  recebe também "prova aberta".
- `ProvaAberturaJob` (a cada minuto) reivindica cada prova em `prova_abertura_notificada`. Só a instância que grava a
  linha envia. O job só considera provas que abriram na última hora.

## Configuração

| Propriedade | Padrão |
|---|---|
| `dateca.notificacoes.abertura.job.enabled` | `true` |
| `dateca.notificacoes.abertura.job.intervalo` | `PT1M` |
| `dateca.avisos.push.intervalo` | `PT5S` |
| `dateca.avisos.limpeza.intervalo` | `PT6H` |

## Tabelas

- V11: `notificacao(id, destinatario_id, tipo, titulo, mensagem, link, chave_dedup, criada_em, lida_em)` e
  `prova_abertura_notificada(prova_id PK, notificada_em)`.
- V42: `notificacao` ganha `conta_id` e `push_pendente`; exatamente um entre `destinatario_id` e `conta_id` é
  preenchido. `aviso_silenciado(aluno_id | conta_id, categoria)` e
  `inscricao_push(aluno_id, endpoint único, p256dh, auth, criada_em)`.
