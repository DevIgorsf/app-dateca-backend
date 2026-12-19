# Banco de questões e correções

Acesse **Questões → Analisar** no painel. A ficha pertence ao ID da questão naquela prova ou ao ID da questão avulsa. Não há propagação automática entre versões ou cópias. Para questões de prova, use o UUID da questão, não o da prova. Para avulsas, use o ID decimal como string.

## Classificação e análise

- `GET /questao/banco` inclui `ficha` e a quantidade de `pendencias` abertas ou em análise. A disciplina editorial prevalece no filtro de matéria. A busca inclui disciplina, especialidade e assunto.
- `PUT /questao/editorial` recebe `ids` (1 a 100), `lote` e `ficha` com os campos `disciplina`, `especialidade`, `assunto`, `resolucao` e `referencia`. Os três primeiros são strings de até 100 caracteres. Uma especialidade exige disciplina. No modo lote, os três campos substituem a classificação anterior, inclusive com valores vazios. Resolução e referência permanecem intactas. Fora do lote, envie só um ID.
- `POST /questao/editorial/semelhantes` recebe `texto` e opcionalmente `ignorar` (ID da prova ou da questão avulsa). Retorna até 20 enunciados com pelo menos 65% de similaridade pelo índice de Dice sobre pares de palavras. A pontuação 100 indica igualdade após normalizar Unicode, espaços e caixa. Confira alternativas, imagens e gabarito antes de tomar uma decisão.
- `POST /questao/editorial/{id}/reutilizar/{job}` acrescenta uma cópia ao rascunho e devolve sua nova versão. Na edição administrativa de uma prova publicada, inclua `?provaId={uuid}`. Salve o rascunho antes da chamada. A cópia exige revisão.

A interface sinaliza taxas de acerto até 20% ou a partir de 95% com pelo menos dez respostas. O alerta não altera a nota ou o gabarito.

## Relatos

O aluno pode enviar `POST /questao/editorial/{id}/relatar` com `motivo` (Gabarito, Enunciado, Alternativas, Imagem ou Outro) e `descricao` (até 1200 caracteres). Um novo envio pelo mesmo aluno para a mesma questão substitui o relato e o reabre.

Em **Questões → Central de correções**, consulte `GET /questao/editorial/revisoes?estado=ABERTA`. A lista retorna até 200 registros por situação, começando pelos mais antigos. Administradores podem enviar `PUT /questao/editorial/revisoes/{id}` com `estado` e `parecer` obrigatório de até 1200 caracteres. Estados aceitos são `ABERTA`, `EM_ANALISE`, `RESOLVIDA` e `DESCARTADA`. Faça a edição da questão separadamente. O parecer é interno e não altera respostas já enviadas.
