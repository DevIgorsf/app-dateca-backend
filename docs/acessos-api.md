# Acessos e planos

Etapas B1 e B2 de [Planos e cobrança](roadmap/cobranca.md), entregues na M4 do [MVP](roadmap/mvp.md). Não há pagamento. Os limites são medidos e comparados, mas **nenhuma operação é negada**.

## Modelo

| Conceito | Regra |
|---|---|
| Público | Aluno ou professor, pelo papel da conta. A administração e o gestor de instituição ficam fora do catálogo. A instituição não é um público: dá vagas a professores e alunos |
| Plano gratuito | Um por público, base de toda conta. Não pode ser desativado nem excluído |
| Outros planos | Criados no painel a partir do gratuito. Sem pagamento, só valem por liberação manual. Inativo não aceita novas liberações, e as existentes continuam |
| Benefício | Por recurso: sem limite, limitado (1 a 100.000) ou bloqueado. Recurso que falta no plano conta como bloqueado |
| Segmentos | Cada plano lista os segmentos do banco. Um segmento presente em algum plano não pode ser excluído |
| Conta comercial | Uma por pessoa. É criada na migração para as contas existentes e na primeira consulta para as novas. Toda conta nova nasce no gratuito |
| Transição | Concessão `LEGADO` sem fim, criada pela V32 para cada conta anterior aos planos. Usa o plano Transição do público, sem limite e com os segmentos que já eram visíveis. Não pode ser revogada pelo painel |
| Liberação | Concessão `MANUAL` com plano, motivo, autor e último dia. Vale até o fim desse dia no fuso dos alunos. Pode ser revogada com motivo |
| Vaga | Participação de professor ou aluno numa instituição com contrato vigente: todos os recursos sem limite e os segmentos do contrato, até o fim do último dia dele. Calculada na consulta, sem concessão gravada. Ver [Instituições](instituicoes.md#i3--acesso-pela-vaga) |
| Direitos | Em cada recurso vale o melhor benefício entre o gratuito, as concessões vigentes e a vaga. No empate com o gratuito, a origem mostrada é ele; entre as demais, a que dura mais. Os segmentos somam |

Mudanças de plano, liberações e revogações ficam em `acesso_historico`, com autor, estado anterior e posterior.

## Recursos e consumo

O consumo é contado nos registros que os módulos já gravam, como no [inventário B0](inventario-comercial.md). O período é fixo por recurso.

| Recurso | Público | Período | Conta |
|---|---|---|---|
| SIMULADO | Aluno | Mês | Simulados criados |
| QUIZ | Aluno | Dia | Questões respondidas no quiz |
| REVISAO | Aluno | Dia | Questões revisadas no caderno |
| PROVA_COLEGAS | Aluno | Mês | Provas e desafios criados. Uma nova versão não conta |
| PROVA_TURMA | Professor | Mês | Provas montadas para turmas |
| TURMA | Professor | Total | Turmas criadas |

Dia e mês seguem o fuso dos alunos. O mês começa no dia 1 e o fim é exclusivo.

## API

`/acessos/me` é de aluno e professor. As demais rotas são exclusivas de ADMIN. Conflitos voltam como 409 com `message`.

| Rota | Uso |
|---|---|
| GET /acessos/me | Plano e consumo de quem está logado, sem motivos, autores e histórico |
| GET /acessos/planos | Planos com benefícios, segmentos e contas. No gratuito, todas as contas do público. Nos demais, as que têm liberação vigente |
| POST /acessos/planos | `{publico, nome, descricao}`. Começa com os benefícios e segmentos do gratuito |
| PUT /acessos/planos/{id} | `{nome, descricao, ativo, revisao, beneficios[{recurso, modo, limite}], segmentos[]}`. Recusa uma revisão antiga |
| DELETE /acessos/planos/{id} | Só um plano que nunca foi liberado |
| GET /acessos/planos/{id}/historico | Últimas 50 mudanças |
| GET /acessos/simulacao | Por recurso: contas do público, contas acima do gratuito no período, quantas a Transição ou uma liberação mantêm e quantas operações passariam do limite atual |
| GET /acessos/contas/{id} | Diagnóstico da conta: recursos com limite, uso, renovação, origem e o que o gratuito daria, segmentos com a origem, concessões e histórico |
| POST /acessos/contas/{id}/liberacoes | `{plano, ate, motivo}`. Plano ativo, não gratuito, do mesmo público. Prazo entre hoje e dois anos. Recusa uma segunda liberação vigente do mesmo plano |
| POST /acessos/contas/{id}/liberacoes/{liberacao}/revogar | `{motivo}`. Recusa a Transição e a liberação já encerrada |

## Telas

- Painel, Planos: abas por público, edição de limites e segmentos, histórico e simulação do gratuito.
- Painel, Contas e suporte: a seção "Plano e acesso" da ficha mostra o diagnóstico e permite liberar e revogar.
- Painel, Meu plano (professor) e aplicativo, Meu plano (aluno): planos vigentes, segmentos e uso no período.

## Ainda não faz

- Negar operações acima do limite. Antes, definir os limites do gratuito com o relatório 3 do inventário no ambiente de uso e adaptar os aplicativos para a resposta 403 com motivo.
- Restringir busca, quiz e simulado aos segmentos do plano. Hoje todos veem os segmentos ativos. Isso passa a importar quando houver um segundo segmento ativo.
- Marcar contas em revisão e impedir contratação, que ainda não existe.

## Verificação

[AcessosIntegracaoTest](../src/test/java/com/dat/dateca/acesso/AcessosIntegracaoTest.java) muda um limite pela API e confere o diagnóstico, a simulação e o histórico. Também libera e revoga com prazo e motivo, confere o acesso por público e repete duas vezes os comandos de transição da V32 sem duplicar contas. [DireitosTest](../src/test/java/com/dat/dateca/acesso/domain/DireitosTest.java) cobre o melhor benefício, o fim exclusivo e os períodos.
