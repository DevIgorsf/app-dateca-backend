# ADR 0005 · Manter autenticação, contratos e telemetria em cada aplicativo

[Índice](../README.md) · Aceita em 21/12/2026 · Conclui a revisão prevista no [ADR 0004](0004-frontends.md)

## Contexto

A AR9 comparou, arquivo por arquivo, o que o painel e o aplicativo do aluno têm em comum.

| Área | Igual nos dois | Diferente por motivo de produto |
|---|---|---|
| Autenticação | Guarda do token, renovação única, encerramento e tratamento de 401, 403 e queda de rede. São cerca de 200 linhas. | Perfis aceitos, destino após o login, retomada da importação, rascunho sem aviso repetido e texto dos avisos |
| Contratos | Evolução por tópico, ranking da prova, dificuldade, situação e visibilidade | Prova, resultado, turma e questão. O aluno não recebe os campos de gestão, e o painel não recebe a tentativa. |
| Telemetria | Formato do sinal, identificadores, classificação de falha, navegação e erros. São cerca de 70 linhas. | Nome do aplicativo, etapas, retomada e resultado no aluno, importação assíncrona no painel |

A comparação também mostrou o risco das cópias. A correção que mantém a sessão durante uma queda de rede entrou no aplicativo do aluno na AR8 e faltava no painel.

## Decisão

Manter o código em cada aplicativo e compartilhar a verificação:

- Três testes são idênticos nos dois repositórios: `user.service.spec.ts` e `auth.interceptor.spec.ts`, em `service/auth`, e `service/telemetria.contrato.spec.ts`.
- `ContratosDosAplicativosTest`, na API, fixa os campos e valores comuns.

Quem altera um desses comportamentos muda os dois aplicativos na mesma entrega.

## Alternativas consideradas

- **Pacote npm.** Exige registro, versão, credencial de instalação no CI e na Vercel, além de publicar o pacote e atualizar os dois aplicativos a cada correção. É muito processo para menos de 300 linhas.
- **Repositório único ou submódulo.** Une os ciclos de entrega que o ADR 0004 decidiu manter separados.
- **Gerar tipos a partir do OpenAPI.** Resolve só os contratos, e poucos são comuns. Pode ser avaliado em cada aplicativo, sem depender de compartilhamento.

## Consequências e revisão

A duplicação continua, agora com divergência detectável. Desde a AR10, o CI de cada aplicativo executa os testes de navegador e compara os três arquivos com o outro repositório. Se só um repositório tiver sido enviado, o job `contrato` falha. Envie o outro e execute o job de novo.

Reabrir a decisão se surgir um terceiro cliente, se os repositórios forem unificados ou se uma correção voltar a ficar em apenas um aplicativo.
