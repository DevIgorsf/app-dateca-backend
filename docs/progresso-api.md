# Progresso do aluno: sequência, meta semanal, conquistas e ranking semanal

Todos os endpoints usam o aluno do token (`StudentService.getAuthenticatedStudent()`). Nenhum recebe id de aluno:
cada um só lê e altera os próprios dados. Quem não é aluno recebe **403**.

"Dia" e "semana" são de Brasília (`America/Sao_Paulo`, o `Clock` de `ClockConfig`). A semana vai de segunda a domingo.

## O que conta como estudo

Toda linha de `desempenho_questao` (prova, simulado, quiz e revisão do caderno) conta para:

- a **sequência**, que soma os dias com pelo menos uma questão respondida;
- a **meta**, que soma as questões respondidas na semana.

Provas em **modo prova ainda abertas** contam para a sequência e para a meta. Elas ficam fora de três lugares, para
não revelar o gabarito antes da hora:

- da conquista "Gabaritou";
- do ranking semanal;
- da evolução do aluno (`/desempenho/me`).

## Endpoints

### `GET /progresso`

```json
{
  "sequencia": { "atual": 3, "melhor": 7, "estudouHoje": false, "ultimoDia": "2026-12-15" },
  "meta": { "questoes": 30, "definida": false, "feitas": 12, "semanaInicio": "2026-12-14", "semanaFim": "2026-12-20" },
  "conquistasDesbloqueadas": 4,
  "conquistasTotal": 12,
  "novasConquistas": [ { "codigo": "SEQUENCIA_3", "titulo": "Embalado", "descricao": "...", "icone": "local_fire_department", "desbloqueadaEm": "2026-12-16T13:02:11Z" } ]
}
```

- `sequencia.atual` segue valendo enquanto o último dia de estudo foi hoje ou ontem. Ela zera na meia-noite de
  Brasília do dia seguinte sem estudo.
- `meta.definida = false` quer dizer que vale a meta padrão de 30 questões.
- `novasConquistas` traz as conquistas desbloqueadas nesta chamada. O app usa essa lista para avisar o aluno.

### `GET /progresso/conquistas`

Devolve o catálogo inteiro, com `desbloqueadaEm = null` nas conquistas ainda bloqueadas.

### `PUT /progresso/meta`

Corpo: `{ "questoes": 50 }`. Aceita de 5 a 1000; fora disso responde **400**. Devolve a `meta` no mesmo formato de
`GET /progresso`.

### `GET /progresso/ranking-semanal`

```json
{ "semanaInicio": "2026-12-14", "semanaFim": "2026-12-20",
  "linhas": [ { "posicao": 1, "studentId": "...", "nome": "Ana", "acertos": 18, "respondidas": 25, "voce": false } ] }
```

- Entram no ranking o próprio aluno e os amigos com amizade aceita (`FriendshipRepository.findFriendIds`).
- A ordem é por acertos na semana. O desempate é por questões respondidas e depois por nome. Cada aluno tem uma
  posição própria, mesmo quando empata.
- Revisões do caderno não contam, porque repetem questões já respondidas.

## Conquistas

O catálogo é fixo: o enum `Conquista`, que tem 12 conquistas. O código de cada uma é gravado em `conquista_aluno`,
com chave primária `(student_id, codigo)`.

Todo novo desempenho dispara a verificação (`DesempenhoRegistradoEvent`). A verificação também roda em
`GET /progresso`.

O desbloqueio usa `INSERT IGNORE`. Por isso é idempotente: verificar de novo, ou duas verificações ao mesmo tempo, não
duplica a conquista nem muda a data.

Alunos que já existiam antes da V10 recebem as conquistas na primeira verificação. Para eles, a data gravada é a data
dessa verificação, e não a data em que alcançaram o critério.

Para tirar uma conquista do catálogo, apague as linhas dela em uma migration. Não renomeie as constantes do enum:
mudar o nome faz os alunos perderem as conquistas já gravadas.

## Tabelas (V10)

- `conquista_aluno(student_id, codigo, desbloqueada_em)`.
- `meta_semanal(student_id PK, questoes, atualizada_em)`.

Sequência, meta feita e ranking não têm tabela: são calculados a partir de `desempenho_questao`.
