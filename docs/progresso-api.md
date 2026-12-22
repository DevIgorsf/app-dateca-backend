# Progresso do aluno: sequência, meta semanal, conquistas e rankings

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
- do ranking semanal, do ranking do mês e da liga da turma;
- da evolução do aluno (`/desempenho/me`).

## Endpoints

### `GET /progresso`

```json
{
  "sequencia": { "atual": 9, "melhor": 9, "estudouHoje": false, "ultimoDia": "2026-12-15",
                 "folgas": 1, "folgaUsadaEm": "2026-12-13" },
  "meta": { "questoes": 30, "definida": false, "feitas": 12, "semanaInicio": "2026-12-14", "semanaFim": "2026-12-20" },
  "conquistasDesbloqueadas": 4,
  "conquistasTotal": 12,
  "novasConquistas": [ { "codigo": "SEQUENCIA_3", "titulo": "Embalado", "descricao": "...", "icone": "local_fire_department", "desbloqueadaEm": "2026-12-16T13:02:11Z" } ]
}
```

- `sequencia.atual` conta os dias estudados na sequência. Hoje ainda não é falta: a sequência vale até a meia-noite
  de Brasília.
- **Folga.** A cada 7 dias estudados na sequência o aluno ganha uma folga, até 2. Um dia sem estudo gasta uma folga
  sozinho e a sequência continua; o dia coberto não soma em `atual`. Sem folga, a sequência zera e as folgas também.
  `folgas` traz as guardadas e `folgaUsadaEm`, o último dia coberto na sequência atual, ou nulo.
- As folgas são calculadas a partir dos dias de estudo, sem tabela. A conquista de sequência usa `melhor`, que também
  conta a sequência mantida por folgas.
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

### `GET /progresso/ranking-mensal`

```json
{ "inicio": "2026-12-01", "fim": "2026-12-31",
  "linhas": [ { "posicao": 1, "studentId": "...", "nome": "Ana", "pontos": 212, "primeiras": 14,
                "acertosDePrimeira": 11, "revisoes": 6, "dias": 9, "voce": false } ],
  "voce": { "posicao": 37, "...": "..." } }
```

Ranking de todos os alunos no mês do calendário, que recomeça no dia 1. O ranking geral, de pontos acumulados, continua
existindo. Os pontos do mês vêm de `desempenho_questao` (`EstudoDoAluno.pontos`):

| Ação | Pontos |
|---|---:|
| Acerto na primeira vez que responde a questão | 10 |
| Erro na primeira vez que responde a questão | 3 |
| Revisão do caderno certa | 4 |
| Revisão do caderno errada | 1 |
| Dia com pelo menos uma questão respondida | 5 |

- Só a primeira resposta de cada questão pontua. Ela é procurada em todo o histórico pela origem da questão, então
  responder de novo, em outro simulado ou no quiz, não soma.
- Provas criadas por alunos ficam fora, porque o autor conhece o gabarito. Provas em modo prova ainda abertas também
  ficam fora até encerrar.
- A revisão só é possível nas questões que vencem no dia, por isso não dá para repetir revisões para ganhar pontos.
- `linhas` traz até 100 alunos. `voce` traz sempre a linha do aluno, mesmo fora das 100 ou com zero pontos.
- Ordem: pontos, depois acertos de primeira, depois nome.

### `GET /progresso/liga?turma={id}`

```json
{ "turmas": [ { "id": "...", "nome": "Turma A" } ], "turma": { "id": "...", "nome": "Turma A" },
  "ranking": { "inicio": "2026-12-21", "fim": "2026-12-27", "linhas": [ "..." ], "voce": { "...": "..." } } }
```

Liga semanal da turma, com os pontos do ranking do mês contados de segunda a domingo. Entram todos os alunos com
matrícula ativa na turma, inclusive os que têm zero pontos.

- Sem `turma`, vale a primeira turma do aluno em ordem de nome. `turmas` lista as opções para o aluno trocar.
- Uma turma que não é do aluno responde **404**.
- O aluno sem turma recebe `turmas` vazia e `turma` e `ranking` nulos.

### `GET /progresso/liga/meta?turma={id}`

```json
{ "questoes": 60, "definida": false, "feitas": 15, "alunos": 2, "semanaInicio": "2026-12-21", "semanaFim": "2026-12-27" }
```

Meta semanal coletiva da turma, que o app mostra na liga. `feitas` soma as questões respondidas de segunda a domingo
por todos os matriculados, sem revisões, pelo mesmo critério do ranking semanal. Quem saiu dos rankings também soma:
a meta mostra só o total.

- Sem definição do professor (`definida = false`), a meta é 30 questões por aluno matriculado.
- Uma turma que não é do aluno responde **404**. A rota é só de STUDENT.
- O professor consulta em `GET /turmas/{id}/meta` e define em `PUT /turmas/{id}/meta` com `{ "questoes": 120 }`, de 1
  a 100000; fora disso responde **400**. A turma precisa ser dele e estar ativa. As rotas são de ADMIN e PROFESSOR.

### `GET /progresso/faculdades?periodo=SEMANA|MES`

```json
{ "periodo": "SEMANA", "inicio": "2026-12-21", "fim": "2026-12-27", "minimo": 3,
  "linhas": [ { "posicao": 1, "faculdade": 7, "nome": "Universidade Federal de Pernambuco", "sigla": "UFPE", "uf": "PE",
                "alunos": 3, "ativos": 2, "pontos": 36, "pontosPorAluno": 12.0, "sua": true } ],
  "sua": { "faculdade": 7, "nome": "Universidade Federal de Pernambuco", "aprovada": true, "linha": { "...": "..." }, "faltam": 0 } }
```

Placar faculdade contra faculdade, com os pontos do ranking do mês. `SEMANA`, o padrão, vai de segunda a domingo e
`MES` vai do dia 1 ao último dia do mês. A ordem é pelos pontos por aluno que escolheu a faculdade, com uma casa
decimal, depois por `ativos` (quem pontuou no período) e pelo nome. Assim uma faculdade pequena disputa com uma grande.

- Entram só as faculdades aprovadas com pelo menos `minimo` (3) alunos. Vêm as 50 primeiras.
- O placar mostra só totais. Quem saiu dos rankings também soma para a faculdade.
- `sua` vem nula para quem não informou a faculdade. A `linha` dela vem nula enquanto a faculdade está fora do placar:
  `aprovada = false` para a sugestão em análise, ou `faltam` colegas para chegar ao mínimo. Fora das 50 primeiras, a
  `linha` vem mesmo assim.
- A rota é só de STUDENT.

## Faculdade do aluno

O aluno informa no perfil onde estuda ou se formou. A administração mantém o catálogo no painel, em Faculdades.

| Rota | Quem | Faz |
|---|---|---|
| `GET /faculdades?busca=` | Aluno | Até 20 faculdades aprovadas cujo nome, sigla ou cidade contém o texto, em ordem de nome |
| `GET /aluno/faculdade` | Aluno | `{ "faculdade": { id, nome, sigla, cidade, uf, aprovada } }`, ou `faculdade` nula |
| `PUT /aluno/faculdade` | Aluno | `{ "faculdade": 7 }` escolhe uma aprovada. `{ "sugestao": { nome, sigla, cidade, uf } }` sugere outra. Responde a escolha |
| `DELETE /aluno/faculdade` | Aluno | Tira a faculdade do perfil |
| `GET /faculdades/catalogo?situacao=` | Admin | Todas, ou só `ATIVA` ou `SUGERIDA`, com quantos alunos escolheram cada uma. Sugestões mais antigas primeiro |
| `POST /faculdades/catalogo` | Admin | Cadastra aprovada |
| `PUT /faculdades/catalogo/{id}` | Admin | Corrige nome, sigla, cidade e UF |
| `POST /faculdades/catalogo/{id}/aprovar` | Admin | Aprova a sugestão com os dados corrigidos |
| `POST /faculdades/catalogo/{id}/juntar` | Admin | `{ "destino": 7 }` leva os alunos para a faculdade aprovada e apaga a origem |
| `DELETE /faculdades/catalogo/{id}` | Admin | Recusa a sugestão ou apaga a faculdade. Quem a escolheu fica sem faculdade |

Regras:

- O nome é único sem diferenciar maiúsculas nem acentos. A sugestão com o nome de uma faculdade que já existe,
  aprovada ou sugerida, leva o aluno para ela. Cadastrar ou corrigir para um nome que já existe responde **409**.
- Nome de 3 a 160 caracteres, sigla até 30, cidade até 80 e UF com a sigla do estado. Fora disso, **400**.
- Escolher uma faculdade sugerida ou que não existe responde **404**.
- A sugestão que fica sem nenhum aluno é apagada, para a fila do painel não acumular nomes abandonados.
- Uma faculdade aprovada com alunos não pode ser apagada (**409**): junte a outra.
- Juntar exige um destino aprovado e diferente da origem.

## Sair dos rankings

`PUT /aluno/ranking` com `{ "aparecer": false }` responde **204** e grava `student.ranking_oculto`. Todo aluno aparece
por padrão. Quem sai deixa de aparecer para os outros nestes lugares:

- o ranking geral, o do mês e a liga;
- os rankings de amigos;
- o ranking das provas.

Os amigos também deixam de receber o aviso de que foram superados por ele. O próprio aluno continua vendo a sua
posição, calculada como se aparecesse. `{ "aparecer": true }` desfaz.

O painel do professor e da administração mostra o ranking geral sem os alunos que saíram. O relatório de cada prova
continua mostrando todos.

`GET /aluno/perfil` traz `rankingOculto`. A lista de amigos traz `apareceNoRanking` em cada amigo. O ranking geral
marca com `voce` a linha do próprio aluno.

## Questão do dia

`GET /questao/do-dia` devolve a questão do dia e, se o aluno já respondeu, a correção:

```json
{ "dia": "2026-12-22", "questao": { "id": "...", "statement": "...", "alternativeA": "..." },
  "resposta": { "answerCorrect": "C", "answer": "A", "result": false, "comment": "..." } }
```

`POST /questao/do-dia/responder` com `{ "resposta": "A" }` registra a resposta e devolve o mesmo formato. Uma segunda
resposta no mesmo dia responde **409**.

- Quem vê o mesmo banco recebe a mesma questão o dia todo. Ela é escolhida entre as questões abertas ao quiz, pelo
  menor resumo de "dia + id".
- A resposta passa pelo quiz: pontua no ranking geral, entra no desempenho e conta como dia de estudo.
- `resposta` é nula enquanto o aluno não responde. Depois da resposta, `questao` pode vir nula se a questão saiu do quiz.
- Sem questão disponível, responde **404**. As rotas são só de STUDENT.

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

Sequência, meta feita e rankings não têm tabela: são calculados a partir de `desempenho_questao`.

## Tabelas (V37)

- `student.ranking_oculto`, falso por padrão.
- `questao_do_dia_resposta`, com chave primária `(student_id, dia)`, guarda a questão, a alternativa, o acerto e a hora.

## Tabelas (V39)

- `meta_turma(turma_id PK, questoes, definida_por, definida_em)`: a meta coletiva definida pelo professor.

## Tabelas (V40)

- `faculdade(id, nome único, sigla, cidade, uf, situacao ATIVA ou SUGERIDA, sugerida_por, criada_em)`: o catálogo.
- `student.faculdade_id`, nulo para quem não informou.
