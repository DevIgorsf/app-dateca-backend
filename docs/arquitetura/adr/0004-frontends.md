# ADR 0004 · Organizar os dois clientes por funcionalidade

[Índice](../README.md) · Aceita como direção de evolução em 20/12/2026

## Contexto

O painel atende professor e ADMIN. O cliente do aluno tem jornadas e permissões distintas. Ambos possuem telemetria e integrações semelhantes.

## Decisão

Manter repositórios e entregas independentes. Extrair clientes HTTP e coordenação de estado por funcionalidade. Compartilhar somente contratos ou utilitários estáveis e testados nos dois consumidores.

## Alternativa considerada

Unificar os aplicativos agora acoplaria ciclos de entrega e exigiria rever rotas e permissões sem demonstrar ganho sobre os fluxos atuais.

## Consequências e revisão

Alguma duplicação permanece até AR9. O [ADR 0005](0005-compartilhamento.md) registra a revisão. Revisar a extração quando os dois consumidores tiverem o mesmo contrato e estratégia de atualização. A API continua responsável pela autorização.
