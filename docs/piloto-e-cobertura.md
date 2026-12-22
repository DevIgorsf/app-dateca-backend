# Piloto e cobertura do banco

M5 do [MVP](roadmap/mvp.md). O piloto mede uso, erros relatados e disposição a pagar de um grupo pequeno com acesso liberado manualmente. A cobertura compara o banco oficial com uma meta por área.

## Piloto

| Conceito | Regra |
|---|---|
| Plano do piloto | Plano de aluno, não gratuito, marcado em Planos (`piloto`). Pode haver mais de um |
| Participante | Conta com liberação `MANUAL` vigente e não revogada de um plano do piloto. Desmarcar o plano ou encerrar a liberação tira a conta do painel. A Transição não conta |
| Início | O da liberação mais antiga entre as vigentes. O uso é contado a partir desse dia |
| Uso | Questões respondidas e dias com estudo (`desempenho_questao`, no fuso dos alunos), simulados criados e erros relatados (`questao_revisao`). Ativo na semana: estudou em algum dos últimos 7 dias |
| Pesquisa | Aparece uma vez no início do aplicativo do aluno, a partir de 7 dias no piloto. Uma resposta por conta: uma faixa ou "Prefiro não responder", com comentário opcional de até 500 caracteres. "Responder depois" esconde só até a próxima entrada |
| Faixas | Por mês, editáveis no painel enquanto ninguém respondeu: de 2 a 10, até 60 caracteres, sem repetir. Começam com Não pagaria, Até R$ 19, De R$ 20 a R$ 39, De R$ 40 a R$ 69 e R$ 70 ou mais |

| Rota | Quem | Faz |
|---|---|---|
| `GET /piloto/pesquisa` | Aluno | `{ pendente, faixas[{ id, ordem, rotulo }] }`. Fora do piloto, antes dos 7 dias ou depois de responder, `pendente` é falso e a lista vem vazia |
| `POST /piloto/pesquisa` | Aluno | `{ faixa, comentario }`, com `faixa` nula para quem prefere não responder. 204. 409 quando a pesquisa não está disponível, a faixa não existe ou a conta já respondeu |
| `GET /piloto/painel` | Admin | Totais, participantes com uso e resposta, distribuição por faixa (com a linha de quem preferiu não responder), comentários e `faixasEditaveis` |
| `PUT /piloto/faixas` | Admin | `{ rotulos: [...] }` substitui as faixas. 409 depois da primeira resposta, para não misturar resultados |

## Cobertura do banco

Conta as questões das provas oficiais publicadas para todos, não retiradas, do segmento escolhido. Uma questão usada em várias provas conta uma vez, pela origem na importação.

| Indicador | Origem |
|---|---|
| Área | `tax_questao.disciplina`. Comparada com a meta sem acento nem caixa. Área sem meta aparece no fim, sem meta; questão sem área é contada à parte |
| Classificada | Tem especialidade ou assunto na taxonomia |
| Comentada | Tem comentário na questão ou resolução no banco editorial |
| Gabarito conferido | A prova está marcada como conferida na página da prova. A marca vale para a versão: uma nova versão começa sem conferência |
| Banca e ano | Da prova importada. Bancas por total, anos do mais recente para o mais antigo |

As metas valem para todos os segmentos: de 1 a 30 áreas, de 0 a 100.000 questões. A V33 cria 200 para cada uma das cinco grandes áreas.

| Rota | Faz |
|---|---|
| `GET /cobertura?segmento=1` | Totais, áreas com meta e quanto falta, questões sem área e bancas com os anos |
| `GET /cobertura/metas`, `PUT /cobertura/metas` | Lista e substitui as metas, `[{ area, minimo }]`. 409 com o motivo quando a lista é inválida |
| `GET /prova/admin/{id}/gabarito-conferido` | `{ conferido, autor, em }` de uma prova oficial. 404 para as demais |
| `PUT /prova/admin/{id}/gabarito-conferido` | `{ conferido }` marca ou desfaz. 409 numa versão já substituída |

Todas as rotas de cobertura são da administração.
