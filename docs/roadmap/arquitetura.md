# Arquitetura | Evolução incremental

[Mapa geral](README.md) · [Arquitetura oficial](../arquitetura/README.md)

**Situação em 21/12/2026.** AR0 a AR10 concluídas. Com AR2 e AR3 concluídas, o inventário comercial B0 pode começar. A partir daí, o planejamento de cobrança pode avançar em paralelo com a migração acadêmica. O primeiro corte preserva o comportamento das contas existentes.

| Fase | Entrega | Evidência de conclusão |
|---|---|---|
| AR0 · Concluída | Decisões, diagramas, contextos e convenções | Índice acessível nos três repositórios, fluxos de avaliação e suporte e regras de dependência documentados. |
| AR1 · Concluída | Testes arquiteturais e inventário de exceções | CI detecta violações novas e não falha pelo legado registrado. Prova negativa documentada. |
| AR2 · Concluída | Formalizar módulos e contratos | Publicar mapa de dependências reais e contratos do primeiro corte. Identificar ciclos e definir sua retirada. |
| AR3 · Concluída | Identidade e suporte | Extrair bloqueio, desbloqueio, revogação, convite e recuperação. Testar concorrência, auditoria, sessão anterior e autorização pela API. |
| AR4 · Concluída | Avaliações e tentativas | Separar casos de uso. Testar limites de prazo, envio concorrente, nota e gabarito adiado. |
| AR5 · Concluída | Importação e banco editorial | Isolar persistência e publicação por contratos. Preservar PDF, imagens, autoria e histórico de versões. |
| AR6 · Concluída | Turmas, aprendizado e gamificação | Exercitar isolamento de duas turmas e verificar que uma submissão não duplica pontos nem revisão. |
| AR7 · Concluída | Painel Angular | Extrair clientes e estado de Contas e Importação. Testar ADMIN e PROFESSOR em rotas e ações protegidas. |
| AR8 · Concluída | Angular do aluno | Separar Turmas, execução e retomada da prova. Testar falha de rede e continuidade da tentativa. |
| AR9 · Concluída | Compartilhamento | Comparar autenticação, contratos e telemetria. Validar a extração em ambos os aplicativos ou registrar por que mantê-los separados. |
| AR10 · Concluída | Verificação contínua | Executar testes arquiteturais, integração e jornadas críticas no CI. Revisar exceções e atualizar os guias. |

## AR1 · Regras e verificação

O [guia de testes](../arquitetura/testes.md) descreve o uso do ArchUnit 1.5.1 com Java 25, o inventário inicial e a prova negativa. O teste verifica classes compiladas e os pacotes esperados.

| Regra | Exemplo para a linha de base | Como demonstrar a proteção |
|---|---|---|
| Domínio novo independente de Spring, JPA e infraestrutura | PrazoResposta é referência positiva. User implementa UserDetails. | Uma dependência Spring introduzida numa classe de domínio testada deve falhar. |
| Aplicação sem acesso direto à persistência concreta | EdicaoProvaService referencia ExamRepository pelo nome completo. | Adicionar dependência de outro repositório concreto deve falhar mesmo dentro de classe já registrada. |
| API sem JDBC ou EntityManager | ContasController contém os dois acessos. | Uma nova dependência de JdbcTemplate em outro controller deve falhar. |
| Comunicação entre contextos via contratos | Importação e publicação têm referências nos dois sentidos. | Na AR2, a regra CONTEXTO e o inventário de arestas acusam referências e arestas novas. |

Registrar cada exceção pela regra, classe de origem e tipo de destino, associando motivo e fase de retirada. Não ignorar pacotes inteiros. Falhar para dependências novas e eliminar exceções obsoletas. Uma alteração no inventário exige revisão explícita. No teste negativo, introduzir a violação temporariamente, verificar se a mensagem identifica origem e destino, retirar a alteração e repetir a suíte. A AR1 não deve reorganizar código produtivo para maquiar a linha de base.

## AR2 · Módulos e ciclos

O [mapa de módulos](../arquitetura/modulos.md) associa cada pacote a um de 14 módulos. O teste falha para classe sem módulo, aresta nova ou obsoleta e ciclo entre arestas aceitas. A linha de base tem 296 referências entre módulos, distribuídas em 41 arestas. Nove módulos formam um único ciclo. Das 41 arestas, 24 seguem a direção de destino e 17 têm fase de retirada. A AR3 retira Identidade e Operação do ciclo. Os demais ciclos terminam na AR6. O documento também define os contratos de identidade, vínculo acadêmico, auditoria, e-mail e operação que a AR3 implementa.

## AR3 · Identidade e suporte

O fluxo de [Contas e suporte](../suporte.md) foi dividido entre Identidade, Acadêmico, Auditoria e Suporte, com contratos e um caso de uso que delimita a transação. A API manteve URL, campos e mensagens. Identidade e Operação saíram do ciclo entre módulos, e o inventário passou de 830 para 816 exceções. Testes com commit real verificam concorrência com a mesma revisão, reversão quando o histórico ou o e-mail falham, e respostas 403 para ADMIN, própria conta, professor e aluno. Os testes de permissões continuam cobrindo as sessões anteriores. Detalhes em [primeiro corte](../arquitetura/modulos.md#primeiro-corte--ar3).

## AR4 · Avaliações e tentativas

A tentativa de prova foi separada em casos de uso de Avaliações, com API, aplicação, domínio e adaptadores próprios. A API manteve rotas, corpos e mensagens. As arestas Avaliações → Aprendizado e Plataforma → Avaliações saíram, e o inventário passou de 816 para 797 exceções. Testes de domínio cobrem o último instante do prazo, o envio único e a correção com alternativas embaralhadas. Testes com commit real verificam envio concorrente, nota e gabarito ocultos até o encerramento e respostas 403 e 404. As exceções restantes da AR4 foram reprogramadas: contratos de Questões na AR5, Acadêmico na AR6 e JPA no domínio legado na AR10. Detalhes em [segundo corte](../arquitetura/modulos.md#segundo-corte--ar4).

## AR5 · Importação e banco editorial

Importação, Questões e Avaliações passaram a se comunicar por contratos, sem mudar rotas, corpos ou códigos de resposta. Sete arestas saíram, Importação ficou fora de ciclos e o inventário passou de 797 para 664 exceções. Testes de integração verificam que PDF, imagens, autoria e histórico de versões são preservados na publicação, na edição e no reuso de questões. A reaplicação da revisão passou para Avaliações e continua corrigindo notas, desempenho e caderno na mesma transação. As consultas SQL do banco editorial a tabelas de outros módulos permanecem e serão avaliadas na AR10. Detalhes em [terceiro corte](../arquitetura/modulos.md#terceiro-corte--ar5).

## AR6 · Turmas, aprendizado e gamificação

Turma, aplicação, desempenho, gamificação e avisos passaram a se comunicar por contratos, sem mudar rotas ou corpos. Oito arestas saíram e quatro entraram por contrato. Não há mais ciclo entre módulos, e o inventário passou de 664 para 470 exceções. Um teste com duas turmas verifica que docente e aluno de uma não veem nem alteram a outra. Outro envia a mesma prova quatro vezes ao mesmo tempo e reprocessa o evento: a entrega, a pontuação, o desempenho, o caderno, as conquistas e os avisos contam uma única vez. Contas sem perfil de aluno passaram a receber 403, e não 500, em amizades, ranking e criação de prova pela rota do aluno. As 470 exceções restantes estão na AR10. Detalhes em [quarto corte](../arquitetura/modulos.md#quarto-corte--ar6).

## AR7 · Painel Angular

O painel separou Contas e Importação em `src/app/features`, com cliente HTTP, fachada de estado, regras puras e tela. Rotas, pedidos à API e textos não mudaram. Regras no ESLint impedem que a tela use o cliente HTTP e que o domínio dependa do Angular, e o CI as executa. Os testes foram escritos contra o código anterior e repetidos sem alteração depois da extração. Eles percorrem 19 rotas com ADMIN e PROFESSOR, usando as guardas e o interceptor reais: 12 são exclusivas do ADMIN e 7 abrem para os dois perfis. Também cobrem conflito de revisão, confirmação única, salvamento durante a edição, falha de rede e publicação por perfil. O CI executa esses testes de navegador desde a AR10. Detalhes nas [convenções Angular](../arquitetura/convencoes.md#angular).

## AR8 · Angular do aluno

O aplicativo do aluno separou Turmas e a prova em `src/app/features`, com a mesma organização e as mesmas regras de ESLint do painel, agora também executadas no CI. Rotas, textos e contratos da API não mudaram. Os testes de caracterização foram escritos contra o código anterior e repetidos sem alteração depois da extração.

Os testes de falha de rede mostraram pontos em que o aluno podia perder respostas ou a sessão, corrigidos nesta fase:

- Um envio que falha não para mais o cronômetro. O envio automático continua acontecendo no fim do tempo.
- O rascunho que não chegou ao servidor é salvo de novo, com espera de 5 a 60 segundos, até a rede voltar. Recusas da API não são repetidas.
- A última marcação é salva quando o aluno sai da tela.
- Há um salvamento por vez, para que um pedido lento não apague uma marcação mais nova.
- Uma queda de rede durante a renovação do token não encerra a sessão enquanto o token atual vale.

Continuam em aberto: fechar a aba até 1,5 segundo depois da última marcação ainda pode perdê-la, e o simulado (`pages/client/simulados`) repete a lógica antiga, sem as correções do cronômetro e do rascunho. Os testes de navegador rodam no CI desde a AR10. Para a validação final, cobrir os [cenários compartilhados](compartilhado.md) e a [ficha de suporte](../suporte.md).

## AR9 · Compartilhamento

A comparação entre o painel e o aplicativo do aluno mostrou menos de 300 linhas de fato comuns em autenticação e telemetria, e poucos contratos iguais. O código continua em cada aplicativo, e a verificação passou a ser compartilhada: três testes idênticos nos dois repositórios e um teste na API que fixa os campos e valores comuns. O [ADR 0005](../arquitetura/adr/0005-compartilhamento.md) traz as alternativas e quando rever a decisão.

A comparação revelou dois problemas de sessão, corrigidos nesta fase. O painel ainda encerrava a sessão quando a rede caía durante a renovação do token, o que o aplicativo do aluno já evitava desde a AR8. Nos dois, o botão Renovar também encerrava a sessão nessa situação. Agora ele volta a aparecer enquanto o token vale.

## AR10 · Verificação contínua

O CI passou a executar os testes de navegador dos dois aplicativos, a comparação dos testes de contrato entre eles e uma jornada completa com banco, API e telas reais: turma, convite, prova, queda de rede, envio e acompanhamento. Um novo teste atribui cada tabela a um módulo e impede escrita fora do dono. A única escrita desse tipo saiu, e 21 leituras ficaram registradas com o motivo. Das 470 exceções de classe, 460 foram aceitas e 10 continuam marcadas para retirada. Detalhes em [testes](../arquitetura/testes.md) e no [ADR 0006](../arquitetura/adr/0006-excecoes.md).

A jornada revelou um defeito, corrigido nesta fase: criar uma questão sem imagem gravava a questão e respondia 500, o que levava o professor a repetir e duplicar.
