# Convenções de implementação

[Arquitetura](README.md) · [Contextos](contextos.md) · [Etapas de adoção](../roadmap/arquitetura.md)

Aplicar ao criar ou extrair uma funcionalidade. Não mover arquivos só para padronizar nomes. Criar apenas os pacotes que o fluxo usa. Preservar a linguagem das APIs existentes e preferir termos do [glossário](contextos.md) no código novo.

## Backend

Modelo sob `com.dat.dateca.<contexto>`. A seta indica dependência de compilação.

~~~mermaid
flowchart TD
    HTTP[api] --> UC[application]
    UC --> D[domain]
    INF[infrastructure] --> UC
    INF --> D
    UC --> CT[contracts]
    AD[Integração entre módulos] --> CT
~~~

| Pacote | Responsabilidade | Limite aplicável a código novo |
|---|---|---|
| domain | Entidades, valores, invariantes, fatos e políticas de negócio | Java e tipos de domínio locais. Sem Spring, JPA, JDBC, DTO HTTP ou relógio global. Receber o instante quando necessário. |
| application | Casos de uso, comandos, consultas e portas de saída | Usa domínio e contratos próprios. Pode delimitar a transação com Spring. Não importar controllers, repositórios Spring Data ou implementações externas. |
| contracts | Operações públicas entre contextos, dados imutáveis e fatos publicados | Java e contratos locais. Sem entidades persistentes, serviços concretos ou tipos de transporte. |
| api | Autenticação do transporte, validação de entrada, mapeamento HTTP | Chama a aplicação ou contratos locais. Sem SQL, EntityManager ou decisão de negócio. |
| infrastructure | Adaptadores de persistência, segurança, arquivos, tarefas e integrações | Implementa portas internas. Pode consumir os contratos publicados por outro módulo. Não usar internals de outro contexto. |

A configuração Spring monta os adaptadores. Uma porta pertence a quem precisa da operação. Para consultar uma turma a partir de Avaliações, definir a necessidade em Avaliações e adaptar a consulta ao contrato público de Acadêmico. Evitar ciclos inclusive entre contratos. Se dois contextos precisarem coordenar a mesma operação, designar um orquestrador e explicitar qual mudança deve ser atômica.

**Persistência.** Manter o MySQL comum. Somente o contexto dono altera seus dados. Para leitura cruzada, preferir uma consulta pública ou projeção autorizada. Uma projeção SQL temporária deve listar tabelas, finalidade, consumidor e fase de retirada. Manter entidades JPA legadas até migrar o caso de uso com testes. Criar migrações Flyway aditivas usando a próxima versão livre. Preservar as migrações já aplicadas e adiar a retirada de colunas até os leitores antigos saírem de uso.

**Transações.** O caso de uso define a unidade de trabalho. Carregar a versão atual, validar a regra, persistir e registrar auditoria atômica onde aplicável. Traduzir falhas de negócio na borda HTTP. Para comunicação externa com retentativas, definir chave de operação, tratamento de duplicatas e recuperação antes de habilitar o envio. Não supor que o rollback do MySQL desfaz um e-mail ou pagamento.

**Segurança.** Extrair o autor da autenticação. Revalidar perfil, vínculo e escopo do recurso no servidor. Uma busca por ID não concede acesso. Aplicar as mesmas regras a detalhes, downloads e exportações. Correlacionar requisições por identificador, sem registrar tokens, respostas, links de convite ou dados de pagamento.

## Angular

Usar `src/app/features/<funcionalidade>` nas novas extrações. Manter as rotas públicas durante a transição. Uma página simples pode usar um serviço de aplicação sem store adicional.

| Parte | Responsabilidade |
|---|---|
| presentation | Componentes, formulários, rotas, acessibilidade e eventos de interface |
| application | Fachada que coordena comandos e estados de carregamento, erro, sucesso e cancelamento |
| infrastructure | Cliente HttpClient, mapeamento de resposta e adaptadores do navegador |
| domain | Tipos e regras puras úteis ao cliente, sem duplicar decisões de autorização do servidor |

Regras do ESLint verificam essas dependências no painel desde a AR7 e no aplicativo do aluno desde a AR8. A tela não importa HttpClient, clientes HTTP nem o endereço da API. A fachada pode ler `HttpErrorResponse` para explicar a falha, mas não usa HttpClient. O domínio não importa Angular nem RxJS. Forneça a fachada no componente da tela, para que o estado comece limpo a cada visita.

Autenticação e telemetria ficam em cada aplicativo, conforme o [ADR 0005](adr/0005-compartilhamento.md). Ao alterar um dos testes comuns, copie para o outro repositório, ajuste o código dos dois e envie ambos. O CI compara os repositórios. Para conferir antes, use a pasta que contém os dois. Sem saída, os arquivos são iguais.

~~~bash
for f in auth/user.service.spec.ts auth/auth.interceptor.spec.ts telemetria.contrato.spec.ts; do
  cmp app-dateca-client-front/src/app/service/$f app-dateca-admin-front/src/app/service/$f
done
~~~

Exemplo em Contas e suporte. O componente coleta o motivo. A fachada garante que exista uma única confirmação em andamento. O cliente envia revisão e comando. Se a API responder 409, permitir atualizar a ficha antes de uma nova confirmação. Nunca repetir automaticamente a ação sensível.

## Revisão de uma mudança

- [ ] Identificar o contexto dono, a operação e a regra que deve continuar verdadeira.
- [ ] Descrever o contrato afetado e as respostas esperadas para sucesso, usuário sem permissão, concorrência e falha.
- [ ] Testar a regra isolada e verificar o adaptador com dados de teste. Para mudança de acesso, incluir outra conta e outro perfil.
- [ ] Verificar migração, compatibilidade de clientes antigos e recuperação. Separar mudanças de comportamento de movimentações de código.
- [ ] Revisar dados de log, correlação e efeitos externos. Documentar a decisão se houver uma nova fronteira ou exceção.

## Verificações atuais

Executar a partir da raiz do repositório correspondente e com ambiente de teste isolado. O backend usa `sh mvnw -B verify` com o banco e as variáveis descritos no [CI](../../.github/workflows/ci.yml). Os dois frontends usam `npm ci`, `npm run build` e `npx tsc --noEmit -p tsconfig.spec.json`. O CI do painel também executa `npm run lint`. Compilar especificações TypeScript não executa os testes. Veja [testes de arquitetura](testes.md) para executar as regras Java e revisar exceções.
