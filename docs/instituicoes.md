# Instituições

M6 do [MVP](roadmap/mvp.md), depois do piloto. A instituição contrata vagas de professor e de aluno. Entregas:

| Entrega | Conteúdo | Situação |
|---|---|---|
| I1 | Cadastro da instituição e do contrato pela administração | Implementada |
| I2 | Gestores (papel próprio no painel), convites por e-mail com aceite, saída. Convite pendente reserva a vaga | A fazer |
| I3 | A vaga aceita dá o acesso do contrato, visível no diagnóstico da conta | A fazer |
| I4 | Turmas da instituição, que só aceitam alunos com vaga dela, e relatórios para o gestor | A fazer |

## I1 · Cadastro e contrato

| Conceito | Regra |
|---|---|
| Instituição | Nome único, sem diferenciar acento nem caixa, com até 120 caracteres. CNPJ opcional, conferido pelos dígitos verificadores e gravado só com os dígitos |
| Situação | Ativa ou inativa. Inativa não recebe contratos. Só inativa quem não tem contrato vigente nem agendado |
| Contrato | Primeiro e último dia, os dois inclusivos, no fuso dos alunos. Até 5 anos. Vagas de professor e de aluno, de 0 a 100.000, com ao menos uma vaga. Um ou mais segmentos do banco. Observação de até 300 caracteres |
| Situação do contrato | Agendado antes do primeiro dia, vigente até o último, encerrado depois dele ou quando a administração encerra antes, com motivo |
| Sobreposição | Contratos de uma instituição não se sobrepõem. Um contrato encerrado antes do fim libera os dias restantes |
| Alteração | Agendado muda tudo. Vigente não muda o primeiro dia e não termina no passado: para isso existe Encerrar. Encerrado não muda |
| Segmento | Um segmento presente em algum contrato não pode ser excluído |

Cadastros, contratos, alterações e encerramentos ficam em `instituicao_historico`, com autor e estado anterior e posterior. As vagas ainda não dão acesso: isso chega com a I3.

| Rota | Faz |
|---|---|
| `GET /instituicoes` | Instituições com o contrato vigente e o próximo agendado |
| `POST /instituicoes` | `{ nome, documento }`. 201 com a ficha |
| `GET /instituicoes/{id}` | Ficha: instituição, contratos do mais recente ao mais antigo e histórico |
| `PUT /instituicoes/{id}` | `{ nome, documento, situacao }` |
| `POST /instituicoes/{id}/contratos` | `{ inicio, fim, vagasProfessor, vagasAluno, segmentos, observacao }` |
| `PUT /instituicoes/{id}/contratos/{contrato}` | Mesmo corpo |
| `POST /instituicoes/{id}/contratos/{contrato}/encerrar` | `{ motivo }` |

Todas são da administração. Regras recusadas respondem 409 com o motivo.
