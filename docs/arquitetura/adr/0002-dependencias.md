# ADR 0002 · Proteger o domínio e inverter dependências

[Índice](../README.md) · Aceita como direção de evolução em 20/12/2026

## Contexto

O pacote domain reúne entidades, formulários e repositórios Spring Data. A importação possui portas para PDF e publicação, mas a aplicação ainda importa persistência.

## Decisão

Aplicar as [regras de dependência](../convencoes.md) em cada novo corte. O domínio guarda invariantes. A aplicação coordena transações. Adaptadores implementam persistência, comunicação e integrações.

## Alternativa considerada

Separar todas as entidades JPA de uma vez multiplicaria mapeamentos e o risco de alterar o comportamento das provas já publicadas.

## Consequências e revisão

Aceitar temporariamente o legado identificado na AR1, sem ampliar exceções. O [ADR 0006](0006-excecoes.md) registra a revisão final. Reavaliar após o primeiro caso de uso de suporte migrado.

## Revisão em 20/12/2026, após a AR3

Decisão mantida. O [primeiro corte](../modulos.md#primeiro-corte--ar3) separou o fluxo de suporte sem alterar URL, campos nem mensagens. O inventário reduziu de 830 para 816 exceções. Três ajustes passam a valer para os próximos cortes:

- Uma operação que precisa da transação do orquestrador declara propagação obrigatória. Assim, uma chamada fora da unidade de trabalho falha imediatamente, em vez de confirmar parte da ação.
- Quando o dono dos dados precisa de informação de outro módulo, declara a necessidade em seu pacote contracts e o outro módulo a implementa. Exemplo: DestinosDeRecuperacao.
- Tipos de contrato que transportam login, e-mail ou conteúdo de mensagem redigem esses campos em toString.
