# Arquitetura | Evolução incremental

[Mapa geral](README.md) · [Arquitetura oficial](../arquitetura/README.md)

**Situação em 20/12/2026.** AR0 documentada. AR1 é a próxima fase. Concluir AR1, AR2 e AR3 antes do inventário comercial B0. A partir daí, o planejamento de cobrança pode avançar em paralelo com a migração acadêmica. O primeiro corte preserva o comportamento das contas existentes.

| Fase | Entrega | Evidência de conclusão |
|---|---|---|
| AR0 · Concluída | Decisões, diagramas, contextos e convenções | Índice acessível nos três repositórios, fluxos de avaliação e suporte e regras de dependência documentados. |
| AR1 · Próxima | Testes arquiteturais e inventário de exceções | CI detecta violações novas e não falha pelo legado registrado. Prova negativa documentada. |
| AR2 | Formalizar módulos e contratos | Publicar mapa de dependências reais e contratos do primeiro corte. Identificar ciclos e definir sua retirada. |
| AR3 | Identidade e suporte | Extrair bloqueio, desbloqueio, revogação, convite e recuperação. Testar concorrência, auditoria, sessão anterior e autorização pela API. |
| AR4 | Avaliações e tentativas | Separar casos de uso. Testar limites de prazo, envio concorrente, nota e gabarito adiado. |
| AR5 | Importação e banco editorial | Isolar persistência e publicação por contratos. Preservar PDF, imagens, autoria e histórico de versões. |
| AR6 | Turmas, aprendizado e gamificação | Exercitar isolamento de duas turmas e verificar que uma submissão não duplica pontos nem revisão. |
| AR7 | Painel Angular | Extrair clientes e estado de Contas e Importação. Testar ADMIN e PROFESSOR em rotas e ações protegidas. |
| AR8 | Angular do aluno | Separar Turmas, execução e retomada da prova. Testar falha de rede e continuidade da tentativa. |
| AR9 | Compartilhamento | Comparar autenticação, contratos e telemetria. Validar a extração em ambos os aplicativos ou registrar por que mantê-los separados. |
| AR10 | Verificação contínua | Executar testes arquiteturais, integração e jornadas críticas no CI. Revisar exceções e atualizar os guias. |

## Especificação de entrada para AR1

Começar com testes de dependências Java sob `src/test/java/com/dat/dateca/arquitetura`. Avaliar ArchUnit com o Java 25 do projeto antes de fixar a versão. Verificar classes compiladas, inclusive tipos qualificados sem import. Não considerar um pacote vazio como evidência de conformidade.

| Regra | Exemplo para a linha de base | Como demonstrar a proteção |
|---|---|---|
| Domínio novo independente de Spring, JPA e infraestrutura | PrazoResposta é referência positiva. User implementa UserDetails. | Uma dependência Spring introduzida numa classe de domínio testada deve falhar. |
| Aplicação sem acesso direto à persistência concreta | EdicaoProvaService referencia ExamRepository pelo nome completo. | Adicionar dependência de outro repositório concreto deve falhar mesmo dentro de classe já registrada. |
| API sem JDBC ou EntityManager | ContasController contém os dois acessos. | Uma nova dependência de JdbcTemplate em outro controller deve falhar. |
| Comunicação entre contextos via contratos | Importação e publicação têm referências nos dois sentidos. | Registrar dependências atuais. Ativar a regra de ciclos por contexto depois de definir o mapa de pacotes em AR2. |

Registrar cada exceção pela regra, classe de origem e tipo de destino, associando motivo e fase de retirada. Não ignorar pacotes inteiros. Falhar para dependências novas e eliminar exceções obsoletas. Uma alteração no inventário exige revisão explícita. No teste negativo, introduzir a violação temporariamente, verificar se a mensagem identifica origem e destino, retirar a alteração e repetir a suíte. A AR1 não deve reorganizar código produtivo para maquiar a linha de base.

As regras Angular serão introduzidas nos cortes AR7 e AR8. Para a validação final, cobrir os [cenários compartilhados](compartilhado.md) e a [ficha de suporte](../suporte.md).
