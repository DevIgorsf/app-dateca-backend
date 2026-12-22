# Provas entre colegas e desafios públicos

Etapa M3 do [MVP](roadmap/mvp.md). O aluno monta provas com questões digitadas e do banco oficial. A administração
retira pelo painel as provas denunciadas.

## Questões do banco

`GET /prova/banco` devolve o banco oficial liberado ao aluno, sem o gabarito. Usa os mesmos filtros do simulado
(`disciplina`, `especialidade`, `assunto`, `banca`, `ano`, `situacao`) e mais `texto`, que procura no enunciado,
e `pagina`, a partir de 0, com 20 questões por página. A mesma questão em várias provas aparece uma vez. As questões
das provas que o aluno ainda vai fazer ficam de fora, pela mesma regra do simulado.

```json
{ "total": 2, "pagina": 0, "tamanho": 20,
  "itens": [{ "id": "…", "enunciado": "…", "alternativas": ["…", "…", "…", "…", null],
              "banca": "PSU-MG", "ano": 2025, "disciplina": "Clínica médica", "especialidade": "Cardiologia",
              "assunto": null }],
  "opcoes": { "…": "mesmo formato de GET /simulado/opcoes" } }
```

Em `POST /prova` e `PUT /prova/{id}`, uma questão do banco vai só com `bancoId`. O servidor copia o enunciado, as
alternativas, o gabarito atual, as imagens e a classificação. Ele recusa com `400` a questão fora do banco liberado,
repetida ou de uma prova que o autor ainda vai fazer.

Em `GET /prova/{id}`, a questão do banco volta com `bancoId` e sem `correctAnswer` e `comment`: nem o autor vê o
gabarito.

## Desafio público

A prova de um aluno com `visibilidade: "TODOS"` é um desafio público. Para publicar, ela precisa de:

- só questões do banco;
- `duracaoMinutos`;
- `gabaritoAoFinal: true` e `dataEncerramento`.

Todos recebem as mesmas questões e o mesmo tempo, com uma tentativa. O gabarito e o ranking saem no encerramento.
`ProvaResumoDTO.desafio` e `ProvaAlunoDTO.desafio` marcam o desafio; `ProvaAlunoDTO.deAluno` marca a prova que pode
ser denunciada.

Regras de todas as provas de alunos:

- quem criou não responde a própria prova (`409`), menos no desafio rápido;
- os pontos não entram no ranking geral, só no ranking da prova;
- o aviso de publicação vai só aos amigos do autor, mesmo no desafio.

## Desafio rápido

`POST /prova/desafio-rapido` com `{ "questoes": 5 }` (5 ou 10; sem corpo, 5) desafia os amigos num toque. Responde
**201**:

```json
{ "id": "…", "questoes": 5, "minutos": 10, "encerramento": "2026-12-29" }
```

- O servidor sorteia as questões do banco oficial liberado, uma por questão de origem e fora das protegidas do autor,
  como na montagem. Sem questões suficientes, responde **400**.
- A prova sai publicada como `AMIGOS`, com 2 minutos por questão, gabarito na entrega e encerramento em 7 dias. Os
  amigos recebem o aviso de publicação.
- Como ninguém escolheu as questões, **o autor também responde**. O tempo dele começa na criação: o app abre a prova
  em seguida. Ele entra no ranking da prova como os outros.
- `ProvaResumoDTO.sorteada` marca o desafio rápido em `GET /prova/minhas`. A edição fica bloqueada, porque o autor já
  começou.
- A rota é só de STUDENT. Os pontos ficam no ranking da prova, como em toda prova de aluno.

## Denúncia e retirada

| Método e rota | Quem | Efeito |
|---|---|---|
| `POST /prova/{id}/denuncia` `{ motivo, detalhe }` | aluno que vê a prova | Uma denúncia por aluno e prova. `motivo`: `OFENSIVO`, `ERRADA`, `COPIA`, `PROPAGANDA` ou `OUTRO`, que exige `detalhe` (até 500 caracteres). `409` para a própria prova, para prova oficial ou de professor e para a repetida |
| `GET /prova/admin/denuncias` | administração | Provas denunciadas, as com pendências primeiro, com autor, participantes e cada denúncia |
| `POST /prova/admin/{id}/retirar` `{ motivo }` | administração | A prova some para todos menos o autor, inclusive para quem está respondendo. O status passa a `Retirada`, as pendentes viram aceitas e o autor recebe o aviso `PROVA_RETIRADA` com o motivo |
| `POST /prova/admin/{id}/restaurar` | administração | Desfaz a retirada |
| `POST /prova/admin/{id}/denuncias/arquivar` | administração | As pendentes viram arquivadas e a prova continua disponível |

O autor de uma prova retirada vê `retiradaMotivo` em `GET /prova/minhas` e `GET /prova/{id}`. Ele não edita nem
publica de novo, mas pode excluir a prova se ninguém a respondeu.

## Tabelas (V31)

- `prova_questao.banco_questao_id`: a questão do banco copiada.
- `prova.retirada_em`, `retirada_motivo`, `retirada_por`.
- `prova_denuncia`: aluno, motivo, detalhe, situação (`PENDENTE`, `ACEITA`, `ARQUIVADA`) e quem decidiu.

## Tabelas (V39)

- `prova.sorteada`: desafio rápido, que o autor também responde.
