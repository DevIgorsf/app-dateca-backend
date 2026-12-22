# Instituições

M6 do [MVP](roadmap/mvp.md), depois do piloto. A instituição contrata vagas de professor e de aluno. Entregas:

| Entrega | Conteúdo | Situação |
|---|---|---|
| I1 | Cadastro da instituição e do contrato pela administração | Implementada |
| I2 | Gestores (papel próprio no painel), convites por e-mail com aceite, saída. Convite pendente reserva a vaga | Implementada |
| I3 | A vaga aceita dá o acesso do contrato, visível no diagnóstico da conta | Implementada |
| I4 | Turmas da instituição, que só aceitam alunos com vaga dela, e relatórios para o gestor | Implementada |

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

Cadastros, contratos, alterações e encerramentos ficam em `instituicao_historico`, com autor e estado anterior e posterior. As vagas dão acesso a partir da I3.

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

## I2 · Gestores, convites e saída

| Conceito | Regra |
|---|---|
| Gestor | Papel `GESTOR`. Entra no painel com o e-mail como login e só vê a área da própria instituição. A administração convida o primeiro; gestores convidam outros, até 10 entre participantes e convites pendentes. Não ocupa vaga |
| Convite | Por e-mail, para gestor, professor ou aluno. Vale 7 dias. Só o resumo SHA-256 do token é gravado. Uma falha no envio desfaz o convite e responde 502 |
| Vaga | Professor e aluno precisam de contrato vigente com vaga livre. Ocupam a vaga os participantes e os convites pendentes no prazo. Vencido, recusado ou cancelado deixa de reservar. O contrato vigente não reduz as vagas abaixo das ocupadas |
| Aceite | No aplicativo, pela conta do mesmo papel cujo e-mail é o do convite: o do perfil do aluno ou do professor, o login do gestor. Exige instituição ativa e, para professor e aluno, contrato vigente |
| Conta nova | Pelo link: o professor informa nome, telefone, matrícula (o login) e senha; o gestor, nome e senha. O aluno usa o cadastro do aplicativo com o e-mail do convite e aceita depois de entrar |
| Uma por vez | Uma conta participa de uma instituição por vez. Para aceitar outro convite, sai antes |
| Saída | A pessoa sai pelo aplicativo; o gestor e a administração removem. O gestor não remove a si mesmo e o único gestor não sai. A saída libera a vaga |

Convites, aceites, recusas, cancelamentos, saídas e remoções entram no histórico da instituição. O acesso que a vaga dá está na I3. Os links levam a `/convite#token=…` no aplicativo do aluno ou no painel; a página tira o token da barra de endereço.

| Rota | Quem | Faz |
|---|---|---|
| `GET /instituicoes/{id}/pessoas` | Administração | Vagas do contrato vigente, participantes e convites que não foram aceitos |
| `POST /instituicoes/{id}/convites` | Administração | `{ email, papel }` |
| `POST /instituicoes/{id}/convites/{convite}/cancelar` | Administração | Cancela um convite pendente |
| `POST /instituicoes/{id}/membros/{membro}/remover` | Administração | Remove quem participa |
| `GET /gestao` e as mesmas três ações sob `/gestao` | Gestor | A própria instituição |
| `GET /convites` | Aluno, professor ou gestor | Convites pendentes para a conta e a participação atual |
| `POST /convites/{id}/aceitar`, `/convites/{id}/recusar`, `/convites/sair` | Aluno, professor ou gestor | Responde ao convite ou sai |
| `POST /convites/abrir` | Público, com o token | `{ token }`: instituição, papel, e-mail e situação do convite |
| `POST /convites/cadastro` | Público, com o token | `{ token, nome, senha, telefone, matricula }`: cria a conta de professor ou gestor e aceita |

As rotas públicas têm limite de tentativas por IP, como o cadastro de alunos.

## I3 · Acesso pela vaga

| Conceito | Regra |
|---|---|
| Acesso | Enquanto o contrato vigora, a vaga aceita de professor ou de aluno dá todos os recursos do público sem limite e os segmentos do contrato. Limites por contrato podem vir com o pagamento (M7) |
| Período | Do aceite até o fim do último dia do contrato, no fuso dos alunos. Encerrar o contrato, sair ou ser removido tira o acesso na hora. Contrato agendado ainda não dá acesso |
| União | A vaga soma ao gratuito e às liberações: em cada recurso vale o melhor benefício. No empate, explica o acesso a origem que dura mais |
| Gestor | Não ocupa vaga e fica fora do catálogo de planos |

O acesso é calculado na consulta, a partir da participação e do contrato vigente, sem gravar concessão: o módulo Acesso lê `VagasInstitucionais`, o contrato do módulo Instituições. A origem `INSTITUICAO` aparece em cada recurso e segmento do diagnóstico, e o campo `instituicao` diz qual é a instituição, se o contrato está vigente e quando termina. A simulação do gratuito conta como mantidas as contas cobertas pela vaga. `GET /convites` informa em `participacao.acessoAte` o último dia de acesso.

## I4 · Turmas da instituição e relatórios

| Conceito | Regra |
|---|---|
| Criação | Ao criar a turma, o professor com vaga e contrato vigente escolhe se ela é dele ou da instituição. `GET /turmas/opcoes` diz se ele pode. O professor avulso só cria turmas próprias |
| Entrada | A turma da instituição só aceita, pelo código do convite, alunos com vaga nela e contrato vigente. Os demais recebem 409 com o motivo |
| Saída do aluno | Quem sai da instituição ou é removido sai também das turmas dela, com o movimento no histórico da turma |
| Saída do professor | A turma fica com a instituição: o professor que sai deixa de vê-la e de administrá-la. A gestão continua acompanhando |
| Gestor | Vê as turmas da instituição, os alunos, o histórico de matrículas e as entregas das provas aplicadas, sem alterar nada e sem o estudo pessoal do aluno. Não vê o código de convite |
| Provas | Continuam do professor que as montou. A instituição mantém o acompanhamento das já aplicadas nas turmas dela |

A coluna `turma.instituicao_id` (V36) marca a turma da instituição. Acadêmico decide as regras pela porta `InstituicoesDasTurmas`, que o módulo Instituições implementa, e Instituições encerra as matrículas pelo contrato `Turmas`. A turma responde `instituicao` e `nomeDaInstituicao`, nulos na turma própria.

| Rota | Quem | Faz |
|---|---|---|
| `GET /turmas/opcoes` | Professor | `{ instituicao: { id, nome } }`, ou nulo sem vaga com contrato vigente |
| `POST /turmas` | Professor | Aceita `daInstituicao: true` |
| `GET /turmas/instituicao` | Gestor | Turmas da instituição com o professor e quantos alunos estão matriculados |
| `GET /turmas/{id}` | Professor ou gestor | O detalhe da turma. O gestor só lê as da própria instituição |

## G5 · Placar entre turmas e relatório semanal

| Conceito | Regra |
|---|---|
| Placar | Turmas ativas da instituição na semana corrente (segunda a domingo, horário de Brasília), ordenadas pelos pontos por aluno, depois por quantos alunos estudaram e pelo nome. Pontos por aluno dividem os pontos da semana pelos alunos matriculados, para a turma pequena competir com a grande |
| Colunas | Professor, alunos, quantos estudaram, questões respondidas, acertos, taxa de acerto (nula sem respostas), meta da turma (a definida pelo professor ou 30 por aluno) e se ela foi batida |
| Relatório | Na segunda, a partir das 7h, cada gestor de instituição com contrato vigente recebe por e-mail o placar da semana anterior com o link para Minha instituição. Cada gestor recebe uma vez por semana, mesmo com reinícios ou várias instâncias |
| Liga | O placar é da gestão. O aluno continua vendo só a liga da própria turma |

| Rota | Quem | Faz |
|---|---|---|
| `GET /turmas/instituicao/placar` | Gestor | `{ instituicao, nome, inicio, fim, turmas: [{ posicao, turma, nome, professor, alunos, ativos, respondidas, acertos, taxaAcerto, pontos, pontosPorAluno, meta, metaBatida }] }` |

O envio fica desligado por padrão, para o ambiente de desenvolvimento não mandar e-mails. Ligue com `DATECA_RELATORIO_SEMANAL=true`. `dateca.gestao.relatorio` muda o intervalo da verificação (padrão `PT30M`) e `DATECA_ADMIN_URL` monta o link do painel.
