# Banco de questões e correções

Acesse **Questões → Analisar** no painel. A ficha pertence ao ID da questão naquela prova ou ao ID da questão avulsa. Não há propagação automática entre versões ou cópias. Para questões de prova, use o UUID da questão, não o da prova. Para avulsas, use o ID decimal como string.

## Classificação e análise

- `GET /questao/banco` inclui `ficha` e a quantidade de `pendencias` abertas ou em análise. A disciplina editorial prevalece no filtro de matéria. A busca inclui disciplina, especialidade e assunto.
- O professor encontra o banco oficial e as próprias questões. `oficial` indica a questão que veio de uma importação da administração. `editavel` indica se a conta pode classificá-la. O banco oficial só é alterado pela administração, que também recebe os relatos dele. O parâmetro `acervo` aceita `OFICIAL` e `PROPRIA`.
- `PUT /questao/editorial` recebe `ids` (1 a 100), `lote` e `ficha` com os campos `disciplina`, `especialidade`, `assunto`, `resolucao` e `referencia`. Os três primeiros são strings de até 100 caracteres. Uma especialidade exige disciplina. No modo lote, os três campos substituem a classificação anterior, inclusive com valores vazios. Resolução e referência permanecem intactas. Fora do lote, envie só um ID.
- `POST /questao/editorial/semelhantes` recebe `texto` e opcionalmente `ignorar` (ID da prova ou da questão avulsa). Retorna até 20 enunciados com pelo menos 65% de similaridade pelo índice de Dice sobre pares de palavras. A pontuação 100 indica igualdade após normalizar Unicode, espaços e caixa. Confira alternativas, imagens e gabarito antes de tomar uma decisão.
- `POST /questao/editorial/{id}/reutilizar/{job}` acrescenta uma cópia ao rascunho e devolve sua nova versão. A rota é exclusiva da administração. Na edição de uma prova publicada, inclua `?provaId={uuid}`. Salve o rascunho antes da chamada. A cópia exige revisão.

A interface sinaliza taxas de acerto até 20% ou a partir de 95% com pelo menos dez respostas. O alerta não altera a nota ou o gabarito.

## Rascunhos de professores

A importação (`/importacao/**`) é exclusiva da administração. As rotas abaixo tratam os rascunhos que professores já tinham.

- `GET /importacao/professores` lista os que aguardam decisão. `impedimento` traz o primeiro problema a corrigir antes de devolver. A lista também traz rascunhos antigos de alunos, que não podem ser devolvidos.
- `PUT /importacao/professores/{id}` recebe `destino`, `autorizado` e `observacao` (até 300 caracteres). A decisão é definitiva e uma segunda tentativa recebe 409.
  - `DEVOLVER` cria uma prova própria do professor. As questões entram no banco dele e nenhum aluno recebe a prova.
  - `OFICIAL` exige `autorizado: true`. O rascunho passa para o administrador, que revisa, escolhe o segmento e publica na estação.
  - `DESCARTAR` encerra o rascunho sem publicar.
- `GET /importacao/meus-rascunhos` mostra ao professor a situação e a observação.

A administração pode abrir e corrigir o rascunho de um professor, mas não publicá-lo diretamente. A tabela `import_jobs` guarda o autor original, quem decidiu e quando.

## Relatos

O aluno pode enviar `POST /questao/editorial/{id}/relatar` com `motivo` (Gabarito, Enunciado, Alternativas, Imagem ou Outro) e `descricao` (até 1200 caracteres). Um novo envio pelo mesmo aluno para a mesma questão substitui o relato e o reabre.

Em **Questões → Central de correções**, consulte `GET /questao/editorial/revisoes?estado=ABERTA`. A lista retorna até 200 registros por situação, começando pelos mais antigos. Somente para questões avulsas, administradores podem enviar `PUT /questao/editorial/revisoes/{id}` com `estado` e `parecer` obrigatório de até 1200 caracteres. Estados aceitos são `ABERTA`, `EM_ANALISE`, `RESOLVIDA` e `DESCARTADA`. Faça a edição da questão separadamente. O parecer é interno e não altera respostas já enviadas.

## Revisão de uma aplicação

Na Central de correções, o professor responsável pela prova ou um administrador pode analisar um relato de questão de prova. A letra usada pelo professor é a do banco, antes do embaralhamento individual.

1. Envie a proposta a `POST /questao/editorial/revisoes/{id}/simular`. Inclua `tipo`, `parecer` interno e `comunicado` ao aluno, ambos obrigatórios e com até 1200 caracteres. Para TEXTO, informe `enunciado`. Para FUTURA ou GABARITO, informe `alternativa` entre A e E.
2. Confira aplicação, turma, versão, entregas, aumentos, reduções e pontos por questão. Envie o objeto de prévia completo a `POST /questao/editorial/revisoes/{id}/publicar`. O servidor bloqueia a prova e recalcula a prévia. Em caso de conflito, refaça a simulação.
3. Consulte `GET /questao/editorial/historico` para ver as decisões no escopo do responsável. O aluno usa `GET /questao/editorial/minhas-revisoes`. O histórico dele omite o parecer, os outros participantes e os valores de nota e comunicação antes da liberação do gabarito.

| Tipo | Efeito |
|---|---|
| TEXTO | Usa o enunciado corrigido nas próximas cópias pelo banco ou pelo editor de importação. |
| FUTURA | Usa o novo gabarito nas próximas cópias. |
| GABARITO | Recalcula todas as entregas da aplicação e usa a nova letra para próximas entregas e cópias. |
| ANULAR | Concede o valor integral inclusive em branco e impede a reutilização sem gabarito. |
| DESCARTAR | Encerra o relato sem mudar a questão ou a nota. |

A migração V23 registra uma publicação por relato e rodada. Um novo envio do aluno abre outra rodada. A transação registra o aprovador, o motivo, os totais e, em recálculos, a pontuação de cada entrega antes e depois. O ranking da prova usa os valores da submissão. As respostas originais permanecem intactas. O recálculo ajusta o desempenho e o caderno sem emitir novo evento de entrega ou de conquista. Cópias em outras aplicações não são alteradas.

## Taxonomia

Em **Administração → Taxonomia**, cada nome é único no respectivo nível em toda a plataforma. Os três níveis são independentes. Ao mesclar, confira se termos homônimos representam o mesmo conceito. A edição de uma ficha continua vinculada à questão. Ao montar uma nova prova, as classificações das questões selecionadas são copiadas para a nova aplicação.

| Operação | Resultado |
|---|---|
| `GET /taxonomia` | Versão, identificadores, nomes principais e alternativos. |
| `POST /taxonomia` | Cadastra `nome` e `nivel` entre DISCIPLINA, ESPECIALIDADE e ASSUNTO. |
| `POST /taxonomia/{id}/nomes` | Adiciona `nome`. Com `principal=true`, preserva o nome anterior como sinônimo. |
| `GET /taxonomia/simular?origem=1&destino=2` | Conta fichas e registros de desempenho associados ao termo de origem. Inclui as revisões do caderno na contagem de registros, sem incluí-las na taxa de evolução. |
| `POST /taxonomia/mesclar` | Recebe a prévia completa. Verifica versão e contagens, transfere os nomes para o destino e mantém a referência anterior para auditoria. |

Essas rotas exigem administrador. A busca textual do banco reconhece nomes alternativos das fichas editoriais. A mesclagem vale para todo o nível selecionado. O histórico não é regravado. Para comparar as leituras, consulte o [guia de desempenho](desempenho-api.md).
