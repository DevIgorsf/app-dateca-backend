# MVP | Banco de questões para residência médica

[Mapa geral](README.md) · [Planos e cobrança](cobranca.md) · [Inventário comercial](../inventario-comercial.md)

**Situação em 22/12/2026.** Decisões, ordem das etapas e recorte do MVP aprovados. A M1 está concluída e a M2 a M5 estão implementadas. Falta conduzir o piloto. A M6 está implementada, com as quatro entregas.

**Produto.** Um banco de questões mantido pela administração, vendido por segmento. O primeiro segmento é Medicina, com foco inicial em processos seletivos de residência médica. Quem contrata um segmento encontra apenas o conteúdo dele.

## Decisões

| Tema | Decisão |
|---|---|
| Usuários | Administrador, instituição, professor e aluno, cada um com recursos próprios |
| Banco oficial | Somente a administração importa e mantém |
| Questão própria | Aluno e professor criam para as próprias provas. Ela não entra no banco nem aparece para reutilização por outra pessoa |
| Segmento | O acesso ao banco é contratado por segmento. Usuários de segmentos diferentes não veem o conteúdo um do outro |
| Gestão de segmentos | A administração cria, edita, ordena e desativa segmentos pelo painel, sem nova versão do sistema |
| Provas de alunos | O aluno cria provas para estudar com colegas e desafios para outras pessoas da plataforma |
| Instituição | Contrata vagas de professor e de aluno. Um ou mais gestores convidam, removem e acompanham |
| Professor avulso | Pode ter turmas. O plano dele não dá benefícios pagos aos alunos |
| Provas do professor | Continuam do autor. A instituição mantém acesso às já aplicadas nas turmas dela |
| Contrato institucional | Cadastrado pela administração no painel. O pagamento pelo site vem depois |
| Gratuito | Aluno e professor terão versão gratuita. O conteúdo dela ainda será definido |

A participação gratuita em provas recebidas e desafios vale por enquanto e será revista junto com o plano gratuito.

## Regras do banco

| | Banco oficial | Questão própria |
|---|---|---|
| Origem | Importação da administração | Digitada por aluno ou professor |
| Quem encontra na busca | Quem tem o segmento | Só o autor |
| Onde pode ser usada | Simulado, quiz, prova e desafio | Provas do próprio autor |
| Quem vê o conteúdo | Quem tem o segmento ou recebeu a prova | O autor e quem recebeu a prova |
| Identificação | Banca, ano e edição | Autor e aviso de não revisada |

- O servidor define a origem e o segmento e confere os dois em toda busca. A tela não decide o acesso.
- Quem erra uma questão própria de outra pessoa pode revisá-la no caderno, mas não reutilizá-la.
- O desafio público usa somente o banco oficial. Todos recebem as mesmas questões e o mesmo tempo, com uma tentativa. O gabarito sai no encerramento.
- Provas e desafios de alunos têm ranking próprio e não somam pontos no ranking geral.
- Em medicina, a conduta correta muda com o tempo. Uma questão pode ser marcada como desatualizada, com explicação, e deixa de ser sorteada sem sair do histórico.

## O que existe e o que muda

| Hoje | Mudança |
|---|---|
| A prova importada guarda instituição, ano e edição. O banco classifica por disciplina, especialidade e assunto | Reaproveitar nos filtros e acrescentar o segmento |
| O simulado sorteia do banco oficial inteiro, com filtros | Restringir ao segmento contratado na M4 |
| O aluno cria provas para amigos ou para todos digitando as questões | Permitir escolher do banco e limitar o público geral a desafios com questões oficiais |

**Dados existentes.** Todo o conteúdo atual fica no segmento Medicina. Questões de provas importadas pela administração viram oficiais. As demais ficam próprias do autor. As importadas por professores entram em uma lista para decisão, sem interromper quem já as usa.

## Segmentos

- Só a administração cria segmentos, em uma tela própria do painel. Cada um tem nome único, descrição, ordem e situação: rascunho, ativo ou inativo. "Medicina" é o primeiro.
- Um segmento em rascunho recebe provas e classificação sem aparecer para os usuários. Ao ser ativado, fica disponível para contratação.
- Desativar um segmento impede novas contratações, mas não interrompe quem já tem acesso. Só um segmento sem questões e sem contratos pode ser excluído.
- Renomear não altera acessos nem histórico. Criação, edição e mudança de situação ficam registradas com autor e data.
- A administração informa o segmento ao importar a prova e pode corrigi-lo depois, com a quantidade de questões afetadas à vista.
- Todas as questões, contratos e buscas registram o segmento desde o MVP.
- Cada prova importada pertence a um segmento. Uma pessoa pode ter mais de um, por contratação própria ou pela instituição.
- Busca, simulado, quiz, desafio, ranking e sugestões consideram o segmento ativo. A tela só mostra o seletor para quem tem mais de um.
- Uma prova recebida de um colega ou professor abre mesmo sem o segmento, mas não libera a busca no banco.
- Ao perder o segmento, a pessoa mantém resultados e histórico.

## Etapas do MVP

O recorte aprovado começa pelo aluno que se prepara para a residência, porque ele decide e paga sozinho. As turmas e a montagem de provas do professor continuam funcionando durante o MVP.

| Etapa | Entrega | Condição para avançar |
|---|---|---|
| M1 · Banco oficial | Tela de segmentos para a administração. Origem e segmento em cada questão. Importação só da administração. Quiz e busca restritos ao banco oficial | Uma questão digitada não aparece no quiz, na busca nem no simulado de outra pessoa, nem por URL direta. A administração cria um segundo segmento em rascunho e nenhum usuário o vê |
| M2 · Simulado de residência | Simulado com o banco inteiro. Filtros por especialidade, assunto, banca, ano, não respondidas e erradas | Um aluno novo monta um simulado sem ter respondido nada antes. Provas em aplicação não vazam |
| M3 · Colegas e desafios | Prova entre colegas com questões do banco ou próprias. Desafio público, denúncia e retirada pelo painel | Dois alunos fazem a mesma prova em condições iguais. O ranking geral não muda |
| M4 · Planos sem pagamento | Planos por público e segmento, limites editáveis no painel, liberação manual com prazo e consumo visível | A administração muda um limite sem nova versão do sistema e explica por que uma conta tem acesso |
| M5 · Piloto | Grupo pequeno de candidatos à residência, com acesso liberado manualmente | Uso, erros relatados, cobertura do banco e disposição a pagar medidos |

## Andamento da M1

- [x] Cadastro de segmentos no painel, com histórico. Medicina reúne todo o conteúdo existente.
- [x] Escolha do segmento ao importar. A nova versão de uma prova herda o segmento. A correção é feita na página da prova, leva as versões anteriores e fica no histórico.
- [x] Banco oficial separado das questões próprias na busca, no quiz, no simulado e na montagem. Um segmento em rascunho esconde o conteúdo oficial de professores e alunos. Quem já começou uma prova consegue terminá-la.
- [x] Importação exclusiva da administração. As provas que professores já importaram continuam deles. Os rascunhos ficam em uma lista na Central de provas, para devolver, levar ao banco oficial com autorização do professor ou descartar.

## Andamento da M2

- [x] Simulado com o banco oficial inteiro, sem exigir respostas anteriores. Até 100 questões e 300 minutos.
- [x] Filtros por área, especialidade, assunto, banca, ano, não respondidas e erradas, com a quantidade de cada opção.
- [x] Questões de provas em aplicação ficam fora do simulado e do quiz até a entrega ou o encerramento.
- [x] A nova versão de uma prova mantém a classificação das questões e o histórico do aluno.
- [ ] Informar banca e ano e classificar as provas já importadas. Sem isso, os filtros ficam vazios.

## Andamento da M3

- [x] O aluno escolhe questões do banco para a prova, com os filtros do simulado e busca no enunciado. O servidor copia o conteúdo e o gabarito, que nem o autor vê.
- [x] Desafio público só com o banco, tempo, modo prova e encerramento. Quem cria não participa e o aviso vai só aos amigos.
- [x] Os pontos de provas e desafios de alunos ficam no ranking da prova e não mudam o ranking geral.
- [x] Denúncia pelo aplicativo e fila no painel para retirar, arquivar ou devolver. O autor recebe o motivo.
- [x] "Grupo específico" saiu da tela. As provas antigas com essa opção passaram para Somente amigos.

## Andamento da M4

As regras estão em [Acessos e planos](../acessos-api.md).

- [x] Planos por público no painel, com limite editável por recurso e segmentos do banco. A mudança vale na hora e fica no histórico.
- [x] Toda conta de aluno ou professor tem o gratuito. As contas existentes receberam a Transição, sem limite e sem prazo.
- [x] Liberação manual de um plano com prazo e motivo, revogável, na ficha de Contas e suporte.
- [x] Diagnóstico de cada conta: limite, uso no período e de onde vem cada acesso. Aluno e professor veem o próprio plano.
- [x] Simulação do gratuito: quantas contas passariam do limite e quantas a Transição ou uma liberação mantêm.
- [ ] Definir os limites do gratuito com o uso real e ligar a aplicação dos limites. Hoje eles só são medidos.
- [ ] Restringir o banco aos segmentos do plano quando houver um segundo segmento ativo.

## Andamento da M5

As regras estão em [Piloto e cobertura do banco](../piloto-e-cobertura.md).

- [x] Plano de aluno marcado como do piloto em Planos. Participa quem tem liberação manual vigente dele.
- [x] Painel do piloto: participantes, dias ativos, questões, simulados e erros relatados desde a entrada.
- [x] Pesquisa de disposição a pagar no início do aplicativo, uma vez, a partir de 7 dias no piloto. Faixas editáveis até a primeira resposta.
- [x] Cobertura do banco por área, banca e ano, com meta editável por área e gabarito conferido marcado na página da prova.
- [ ] Escolher o grupo, liberar o plano do piloto e acompanhar por pelo menos duas semanas.
- [ ] Com os resultados, definir os limites do gratuito e o preço.

## Depois do MVP

| Etapa | Entrega |
|---|---|
| M6 · Instituição | Cadastro, gestores, convites aceitos, vagas separadas, turmas e relatórios. Convite pendente reserva a vaga e a saída a libera |
| M7 · Pagamento | Etapas B3 a B6 de [Planos e cobrança](cobranca.md), com titular pessoa ou instituição |
| M8 · Novo segmento | Ativação do segundo segmento, contratação adicional e troca de segmento na tela |

M4 cumpre B1 e B2 com o novo catálogo. P1 e os demais itens do professor entram junto com a M6, quando o painel docente passa a servir às instituições.

## Andamento da M6

Dividida em quatro entregas em [Instituições](../instituicoes.md). Gestor com papel próprio no painel, convite por e-mail com aceite e turma da instituição escolhida pelo professor.

- [x] I1 · Cadastro da instituição e do contrato pela administração: vagas de professor e de aluno, segmentos, período, encerramento e histórico.
- [x] I2 · Gestores, convites por e-mail com aceite e saída. Convite pendente reserva a vaga.
- [x] I3 · A vaga aceita dá o acesso do contrato: todos os recursos sem limite e os segmentos do contrato, enquanto ele vigora.
- [x] I4 · Turmas da instituição, que só aceitam alunos com vaga nela, e relatório das turmas para o gestor.

## Gamificação e professor

Recursos além do banco, priorizados na análise de mercado de dezembro de 2026. Cada entrega é um commit, nesta ordem:

- [x] G1 · Aluno: ranking do mês, liga da turma, sair dos rankings e questão do dia. Veja [Progresso](../progresso-api.md).
- [x] G2 · Professor: planilha da turma em CSV e aula ao vivo em sala. Veja [Aula ao vivo e planilha](../aula-ao-vivo-api.md).
- [x] G3 · Colegas: desafio rápido com amigos, meta coletiva da turma e sequência com folga. Veja
  [Progresso](../progresso-api.md) e [Provas de alunos](../provas-de-alunos-api.md#desafio-rápido).
- [x] G4 · Revisão atribuída: do relatório da prova aplicada, o professor manda questões do tópico mais errado para
  quem errou. Veja [Revisão atribuída](../revisao-atribuida-api.md).
- [x] G5 · Gestor: placar entre turmas e relatório semanal por e-mail.
- [x] G6 · Placar faculdade contra faculdade, na semana e no mês. O aluno informa a faculdade no perfil, pelo catálogo
  do painel ou por sugestão aprovada pela administração. Veja [Progresso](../progresso-api.md#faculdade-do-aluno).
- [x] G7 · Duelo ao vivo entre dois amigos: as mesmas questões do quiz ao mesmo tempo, 20 segundos cada. Veja
  [Duelo ao vivo](../duelo-ao-vivo-api.md).

## Notificações

Detalhes em [Notificações](../notificacoes-api.md). Módulo Avisos com domínio, casos de uso, portas e adaptadores.

- [x] N1 · Central de avisos também no painel, para professor, gestor e administração: aluno novo na turma, respostas em prova aplicada, denúncia de prova, faculdade sugerida e convite aceito.
- [x] N2 · O que receber: cada pessoa desliga as categorias opcionais; prazo, revisão, prova retirada e denúncia são obrigatórias.
- [x] N3 · Convite de duelo e último dia de prova no celular, por Web Push com VAPID, sem serviço pago. Desligado sem as chaves.
- [x] N4 · Limpeza: lidas saem depois de 90 dias e não lidas depois de 180.

## Plano em grupo

Detalhes em [Acessos e planos](../acessos-api.md#plano-em-grupo). Decidido em 22/12/2026.

- [x] PG1 · Plano de aluno marcado como em grupo no painel. A administração libera o plano ao titular, como as outras liberações, enquanto não há pagamento.
- [x] PG2 · O titular compartilha um código ou link com até 4 colegas (5 pessoas no total), troca o código e remove membros. O membro sai quando quiser. Uma conta é membro de um só grupo.
- [x] PG3 · O membro recebe os benefícios dos planos em grupo do titular enquanto a liberação dele vale, com a origem GRUPO no diagnóstico e na simulação. Avisos de entrada, saída e remoção.
- [ ] Com a cobrança ([B3](cobranca.md#7-sequência-de-implementação)), o titular passa a ser quem paga o plano em grupo.

## Cobertura do banco

O valor do MVP depende do conteúdo. Antes do piloto, definir e acompanhar no painel, em Cobertura do banco:

- as cinco grandes áreas: clínica médica, cirurgia, pediatria, ginecologia e obstetrícia, medicina preventiva e social;
- as bancas e os anos prioritários;
- o mínimo de questões por área para não repetir questões em simulados seguidos;
- quantas questões têm gabarito conferido, classificação e comentário.

## Decisões pendentes

1. Definir o que o plano gratuito oferece e os limites iniciais. Podem ser ajustados no painel durante o piloto.
2. Escolher as bancas e os anos da primeira carga.
3. Confirmar com apoio jurídico o uso comercial das questões das bancas e das imagens clínicas. Registrar a origem de cada prova.
4. Decidir se quem perde o segmento continua revisando no caderno as questões oficiais que errou.
5. Decidir o destino da importação dos professores que já a utilizam. A transição do [B0](../inventario-comercial.md) preserva os recursos atuais e precisa dessa exceção.
