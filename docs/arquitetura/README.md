# Arquitetura do DATECA

**AR0 · 20/12/2026** · [Roadmap de arquitetura](../roadmap/arquitetura.md) · [Mapa de produto](../roadmap/README.md)

O DATECA evolui como um monólito modular. Os dois aplicativos Angular usam a mesma API Spring Boot. Cada contexto de negócio passa a controlar suas regras e sua escrita no banco. A migração será feita por fluxo, preservando URLs, dados e comportamento observável.

| Para decidir | Consulte |
|---|---|
| Como executar as regras e revisar exceções | [Testes de arquitetura](testes.md) |
| A qual módulo pertence um pacote, quais dependências são aceitas e quais contratos a AR3 implementa | [Módulos, dependências e contratos](modulos.md) |
| Onde implementar uma regra e quem pode alterar o dado | [Mapa de contextos e fluxos](contextos.md) |
| Quais dependências aceitar em uma revisão | [Convenções de implementação](convencoes.md) |
| Por que manter uma API e um banco compartilhado | [ADR 0001 · Monólito modular](adr/0001-monolito.md) |
| Como isolar regras de HTTP, persistência e fornecedores | [ADR 0002 · Direção das dependências](adr/0002-dependencias.md) |
| Como impedir que um pagamento conceda acesso administrativo | [ADR 0003 · Decisões de acesso](adr/0003-acesso.md) |
| Como organizar os dois clientes Angular | [ADR 0004 · Frontends](adr/0004-frontends.md) |
| O que compartilhar entre os clientes Angular | [ADR 0005 · Compartilhamento](adr/0005-compartilhamento.md) |
| Quais exceções de arquitetura foram aceitas | [ADR 0006 · Exceções](adr/0006-excecoes.md) |

## Visão atual de execução

~~~mermaid
flowchart LR
    Aluno["Angular aluno · 4200"] -->|HTTP| API["Spring Boot · 8080"]
    Painel["Angular professor e ADMIN · 4201"] -->|HTTP| API
    API --> DB[(MySQL)]
    API --> Arquivos["PDFs e imagens"]
    API --> SMTP["E-mail"]
    API -.-> IA["Extração opcional por IA"]
    Prometheus -->|Coleta autenticada| API
    Grafana --> Prometheus
~~~

As portas são locais. O painel reúne professor e ADMIN. A API autoriza cada operação, inclusive chamadas diretas. O editor de importação atual fica no painel. O app do aluno preserva redirecionamentos antigos. Os dois clientes enviam sinais de uso, que não comprovam identidade nem concessão de acesso. Veja [operação](../operacao.md) e [suporte](../suporte.md).

## Ponto de partida verificável

A referência anterior à AR0 é o backend `a31efd4`, o painel `094ba22` e o aluno `f1c1031`. A estrutura atual é híbrida. Os nomes de destino no mapa orientam código novo. Nenhum pacote foi movido na AR0 nem na AR2.

| Evidência | Decisão de migração |
|---|---|
| [ImportJobApplicationService](../../src/main/java/com/dat/dateca/importacao/application/ImportJobApplicationService.java) usa portas para PDF, armazenamento e publicação, e importava o repositório da infraestrutura até a AR5. | Separado na AR5 pela porta `ImportJobs`. Ver [terceiro corte](modulos.md#terceiro-corte--ar5). |
| [EdicaoProvaService](../../src/main/java/com/dat/dateca/importacao/application/EdicaoProvaService.java) acessava repositórios de importação, publicação e prova. | Separado na AR5 pelo contrato `PublicacaoExames`. Ver [terceiro corte](modulos.md#terceiro-corte--ar5). |
| [PrazoResposta](../../src/main/java/com/dat/dateca/domain/prova/PrazoResposta.java) é um objeto de valor independente. [TentativasProva](../../src/main/java/com/dat/dateca/avaliacoes/application/TentativasProva.java) valida o estado e [ProvaTentativa](../../src/main/java/com/dat/dateca/domain/prova/ProvaTentativa.java) recusa rascunho fora do prazo e segundo envio. | Separado na AR4. Ver [segundo corte](modulos.md#segundo-corte--ar4). |
| ContasController reunia HTTP, SQL, bloqueio de linha e auditoria. [User](../../src/main/java/com/dat/dateca/domain/user/User.java) implementa UserDetails. | Extraído na AR3 em Identidade, Acadêmico, Auditoria e Suporte. Ver [primeiro corte](modulos.md#primeiro-corte--ar3). A AR4 publicou `ContaAutenticada`. Desde a AR6, os demais módulos recebem `ContaAutenticada` e `User` fica restrito a Identidade. |
| TurmaService reunia turma, convocação e publicação de prova. AvisosService lia provas, desempenho e amizades para montar mensagens. | Separados na AR6. Ver [quarto corte](modulos.md#quarto-corte--ar6). |
| O painel usava HttpClient nas telas de Contas e da estação de importação. O app do aluno o usa em Turmas e Revisões. | Contas e a estação de importação foram separadas na AR7. Turmas e a execução da prova no app do aluno foram separadas na AR8. Revisões continua com HttpClient na tela. |

## Como manter as decisões

Alterações locais seguem as convenções. Para mudar fronteiras, direção das dependências, garantias transacionais ou contratos compartilhados, adicione um ADR numerado em [adr](adr/) com data, estado, contexto, decisão, alternativa, consequências e critério de revisão. Registre a substituição nos dois documentos e atualize este índice. Um ADR aceito descreve a direção acordada. A implantação de cada mudança é acompanhada no roadmap.
