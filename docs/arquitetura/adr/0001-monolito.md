# ADR 0001 · Manter um monólito modular

[Índice](../README.md) · Aceita como direção de evolução em 20/12/2026

## Contexto

Provas, tentativas e correções dependem de consistência transacional. A API e o banco atuais já suportam essas operações.

## Decisão

Manter um processo Spring Boot e um MySQL. Organizar por contexto com escrita própria, contratos públicos e eventos internos. Migrar fluxos completos gradualmente.

## Alternativa considerada

Separar serviços agora exigiria implantar e observar vários processos e coordenar falhas distribuídas durante a migração.

## Consequências e revisão

As entregas do backend continuam conjuntas. Reavaliar extração quando houver necessidade medida de escala, isolamento ou implantação independente de um contexto.
