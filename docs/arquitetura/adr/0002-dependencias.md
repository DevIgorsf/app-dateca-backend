# ADR 0002 · Proteger o domínio e inverter dependências

[Índice](../README.md) · Aceita como direção de evolução em 20/12/2026

## Contexto

O pacote domain reúne entidades, formulários e repositórios Spring Data. A importação possui portas para PDF e publicação, mas a aplicação ainda importa persistência.

## Decisão

Aplicar as [regras de dependência](../convencoes.md) em cada novo corte. O domínio guarda invariantes. A aplicação coordena transações. Adaptadores implementam persistência, comunicação e integrações.

## Alternativa considerada

Separar todas as entidades JPA de uma vez multiplicaria mapeamentos e o risco de alterar o comportamento das provas já publicadas.

## Consequências e revisão

Aceitar temporariamente o legado identificado na AR1, sem ampliar exceções. Reavaliar após o primeiro caso de uso de suporte migrado.
