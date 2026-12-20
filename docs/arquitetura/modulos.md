# AR2 · Módulos, dependências e contratos

[Arquitetura](README.md) · [Contextos](contextos.md) · [Testes](testes.md) · [Roadmap](../roadmap/arquitetura.md) · [Arestas](../../src/test/resources/arquitetura/contextos.tsv)

**AR2 · 20/12/2026.** Este documento registra três decisões. Primeiro, a qual módulo pertence cada pacote. Segundo, quais dependências entre módulos existem no bytecode e quais devem permanecer. Terceiro, quais contratos a AR3 deve implementar no primeiro corte. O [teste de arquitetura](../../src/test/java/com/dat/dateca/arquitetura/ArquiteturaTest.java) verifica esse mapa em cada build. Nenhuma classe de produção foi movida.

## Mapa de módulos

Uma classe pertence ao módulo da entrada mais específica que a cobre. Uma classe de `com.dat.dateca` sem entrada no mapa falha o teste. Um novo pacote exige atualizar o mapa no teste e esta tabela.

| Módulo | Pacote de destino | Origem atual | Responsabilidade |
|---|---|---|---|
| Plataforma | sem pacote próprio | DatecaApplication, infra.config, infra.doc, infra.exception, infra.job, shared, domain.Pagina, HomeController | Configuração, paginação, armazenamento de arquivos e execução única de tarefas. Não depende de módulos de negócio. |
| Comunicação | comunicacao | domain.email | Entrega de e-mail |
| Operação | operacao | operacao | Sinais de uso, métricas da API, sondas e batimento de tarefas |
| Auditoria | auditoria | sem classes; tabela suporte_historico gravada pelo suporte | Registro e consulta de ações administrativas |
| Identidade | identidade | domain.user, infra.security, AuthenticationController | Conta, papel, credenciais, sessão, convite e bloqueio administrativo |
| Acadêmico | academico | domain.student, professor, course, turma e seus controllers | Perfil, matrícula, disciplina e turma |
| Avisos | avisos | domain.notificacao, NotificacaoController | Avisos dentro dos aplicativos |
| Social | social | domain.friendship, FriendshipController | Amizades e bloqueios entre perfis |
| Questões | questoes | domain.question, QuestionController, BancoEditorialController, TaxonomiaController | Banco editorial, correção e taxonomia |
| Avaliações | avaliacoes | exam, domain.prova, domain.simulado, ProvaController, SimuladoController | Publicação, aplicação, tentativa, submissão e simulado |
| Importação | importacao | importacao | Arquivo, extração e rascunho revisável |
| Aprendizado | aprendizado | domain.desempenho, domain.caderno e seus controllers | Desempenho e revisão espaçada |
| Gamificação | gamificacao | domain.gamificacao, domain.ranking e seus controllers | Pontos, metas e ranking |
| Suporte | suporte | suporte | Atendimento administrativo de contas |

A AR2 divide dois contextos do [mapa de negócio](contextos.md) em módulos separados, porque suas partes ficam em posições diferentes no grafo. **Operação** registra métricas solicitadas por outros módulos e fica na base. **Suporte** coordena ações sobre contas e fica no topo. Juntos, formariam um ciclo com Identidade. **Comunicação** entrega e-mails e não lê dados acadêmicos. **Avisos** ainda monta mensagens a partir de provas, desempenho e amizades. Com Comunicação separada, Identidade pode enviar convites sem depender de Acadêmico.

## Dependências reais

O teste conta pares distintos de classe de origem e tipo de destino entre módulos diferentes. Dependências da Plataforma para um módulo de negócio entram na contagem. Dependências de um módulo para a Plataforma não entram. Os relatórios `target/arquitetura-contextos.tsv` e `target/arquitetura-contextos-detalhe.tsv` são gerados em cada execução.

Na linha de base, há 296 referências, partindo de 81 classes e formando 41 arestas. Ainda não há pacote `contracts`, portanto toda referência registrada atinge um tipo interno. A tabela mostra a contagem por origem e destino. A fase indica quando a aresta deve deixar de existir. Uma célula sem fase indica uma direção aceita.

| Origem ↓ · Destino → | Identidade | Acadêmico | Social | Questões | Avaliações | Importação | Aprendizado | Avisos | Comunicação | Operação |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Identidade | | 2 · AR3 | | | | | | | 1 | 1 |
| Acadêmico | 18 | | | 1 · AR5 | 10 · AR6 | | | 3 | | |
| Social | | 5 | | | | | | | | |
| Questões | 14 | 18 | | | 36 · AR5 | 8 · AR5 | 4 · AR5 | 3 | | |
| Avaliações | 8 | 8 | 5 | 22 | | 12 · AR5 | 2 · AR4 | | | 1 |
| Importação | 1 | | | | 13 | | | | | |
| Aprendizado | 4 | 4 | | 5 | 24 | | | | | |
| Gamificação | | 7 | 4 | | 1 | | 6 | | | |
| Avisos | | 5 · AR6 | 2 · AR6 | | 8 · AR6 | | 6 · AR6 | | | |
| Operação | 1 · AR3 | | | | | | | | | |
| Suporte | 3 | | | | | | | | | |
| Plataforma | | | 6 · AR6 | | 6 · AR4 | 6 · AR5 | 2 · AR6 | | | |

**Ciclo atual.** Nove módulos formam um único componente fortemente conexo: Identidade, Operação, Acadêmico, Social, Questões, Avaliações, Importação, Aprendizado e Avisos. Uma mudança em qualquer um deles pode exigir recompilar e testar os demais. Os menores ciclos mostram a origem do problema.

| Ciclo | Referências que o fecham |
|---|---|
| Identidade ↔ Acadêmico | SessionService carrega Student. Perfis referenciam User. |
| Identidade ↔ Operação | SecurityFilter registra métricas em Operacao. Sondas reutilizam DadosTokenJWT. |
| Avaliações ↔ Importação | ExamPublicationService implementa a porta da Importação. EdicaoProvaService altera Exam e Prova diretamente. |
| Avaliações ↔ Questões | BancoEditorialService, CorrecaoBanco e RevisaoAplicacaoService alteram provas e submissões. |
| Avaliações ↔ Acadêmico | TurmaService publica provas. ProvaService consulta Convocacoes. |
| Avaliações ↔ Aprendizado | Simulados e ProvaRepository leem desempenho. Desempenho consome os fatos da prova. |
| Avisos ↔ Acadêmico, Avaliações, Aprendizado e Social | Convocações criam avisos. AvisosService lê os dados de origem para montar o texto. |
| Questões ↔ Acadêmico | Course mapeia a coleção de questões. Question referencia a disciplina e o professor. |

## Direção de destino

As 24 arestas marcadas como ALVO formam um grafo sem ciclos. O teste falha se uma aresta ALVO fechar um ciclo. Uma aresta ALVO aceita a direção, mas o acesso deve ocorrer por `<destino>.contracts`. As referências atuais permanecem no inventário de classes com a regra CONTEXTO até a fase do módulo de origem.

~~~mermaid
flowchart BT
    COM[Comunicação]
    OP[Operação]
    AV[Avisos]
    ID[Identidade] --> COM
    ID --> OP
    AC[Acadêmico] --> ID
    AC --> AV
    SO[Social] --> AC
    QU[Questões] --> AC
    QU --> ID
    QU --> AV
    AVA[Avaliações] --> QU
    AVA --> SO
    AVA --> AC
    AVA --> ID
    AVA --> OP
    IM[Importação] --> AVA
    IM --> ID
    AP[Aprendizado] --> AVA
    AP --> QU
    AP --> AC
    AP --> ID
    GA[Gamificação] --> AP
    GA --> AVA
    GA --> SO
    GA --> AC
    SU[Suporte] --> ID
~~~

A seta indica dependência de compilação. Fatos publicados, como ProvaRespondidaEvent, ficam no contrato do módulo que os publica. O consumidor depende do publicador. Avisos permanece na base: o módulo que produz o fato monta o conteúdo e solicita a entrega. Nenhum módulo de negócio depende da Plataforma no sentido inverso. Cada módulo traduz seus erros na borda HTTP ou usa um erro genérico da Plataforma.

## Retirada das arestas

| Fase | Arestas retiradas | Como retirar | Ciclo restante após a fase |
|---|---|---|---|
| AR3 | Identidade → Acadêmico. Operação → Identidade | Montar a sessão apenas com a conta. A sonda passa a usar tipo próprio para a resposta do login. O filtro HTTP usa o contrato de Operação. | Identidade e Operação saem do ciclo. Restam sete módulos. |
| AR4 | Avaliações → Aprendizado. Plataforma → Avaliações | Definir em Avaliações a porta de desempenho que o simulado consulta. Implementá-la em Aprendizado. Traduzir erros de prova na própria API. | Sete módulos. |
| AR5 | Avaliações → Importação. Questões → Avaliações, Importação e Aprendizado. Acadêmico → Questões. Plataforma → Importação | Avaliações publica `PublicarProva` em `avaliacoes.contracts` e a Importação o consome. Reaplicar revisão e correção passa a ser caso de uso de Avaliações. Importação publica no banco por contrato de Questões. Course deixa de mapear questões. | Importação fica fora de ciclos. Os outros seis permanecem. |
| AR6 | Acadêmico → Avaliações. Avisos → Acadêmico, Aprendizado, Avaliações e Social. Plataforma → Aprendizado e Social | A aplicação para a turma passa a Avaliações. Avisos recebem destinatário e conteúdo prontos. | Nenhum ciclo entre módulos. |

Ao concluir uma retirada, apague a linha em [contextos.tsv](../../src/test/resources/arquitetura/contextos.tsv) e as linhas CONTEXTO correspondentes em [legado.tsv](../../src/test/resources/arquitetura/legado.tsv). O teste acusa a aresta obsoleta se ela for mantida no inventário. Ao fim da AR6, o inventário de arestas deve conter somente ALVO.

## Contratos do primeiro corte

A AR3 extrai o fluxo de [Contas e suporte](../suporte.md) de [ContasController](../../src/main/java/com/dat/dateca/suporte/ContasController.java). Os contratos abaixo definem o comportamento que a AR3 deve implementar. Os tipos ainda não existem no código. Cada contrato usa apenas Java e tipos de outros pacotes `contracts`. A regra CONTRATOS falha se um tipo em `contracts` depender de Spring, JPA ou de um tipo interno.

~~~java
// identidade.contracts
enum Papel { ADMIN, PROFESSOR, STUDENT }
record ContaAutenticada(long contaId, Papel papel) {}            // substitui User fora de Identidade
record SituacaoAcesso(long contaId, Papel papel, boolean bloqueada, boolean convitePendente, long revisao) {}
enum AcaoAcesso { BLOQUEAR, DESBLOQUEAR, REVOGAR, CONVIDAR, RECUPERAR }
record PedidoAcesso(long contaId, long autorId, AcaoAcesso acao, String destino) {} // destino só em CONVIDAR e RECUPERAR
record Transicao(SituacaoAcesso anterior, SituacaoAcesso posterior, String efeito) {}
interface AcessoContas {
    Optional<SituacaoAcesso> consultar(long contaId);
    SituacaoAcesso reservar(long contaId);   // exige transação. Bloqueia a conta até o commit. AcessoNegado se ausente ou ADMIN.
    Transicao aplicar(PedidoAcesso pedido);  // exige reserva na mesma transação. TransicaoInvalida se a situação já vigora.
}

// academico.contracts
record VinculoConta(long contaId, String perfil, String matricula, String email, boolean consistente) {}
interface VinculosAcademicos {
    Optional<VinculoConta> daConta(long contaId);
    Optional<String> emailParaEnvio(long contaId);  // bloqueia o cadastro até o commit
}

// auditoria.contracts
record EventoSuporte(long alvo, long autor, String acao, String motivo, String anterior, String posterior, String correlacao) {}
record EventoRegistrado(EventoSuporte evento, Instant data) {}
interface HistoricoSuporte {
    void registrar(EventoSuporte evento);    // exige transação. Uma falha reverte a ação.
    List<EventoRegistrado> recentes(long alvo, int limite);
    Optional<String> motivoDoBloqueioVigente(long alvo);
}

// comunicacao.contracts
record Email(String destino, String assunto, String corpo) {}
interface EntregaEmail { void enviar(Email email); }  // síncrono. Uma falha reverte o convite ou a recuperação.

// operacao.contracts
interface RegistroOperacao {
    void api(String rota, int status, UUID operacao, UUID requisicao, long ms);
    void tarefaConcluida();
}
~~~

**Orquestração.** Um caso de uso em `suporte.application` delimita a transação. Ele reserva a conta, confere se o alvo é outro usuário, o vínculo, a revisão esperada e o motivo. Para convite e recuperação, confirma o e-mail mascarado com `emailParaEnvio`. Depois aplica a ação e registra o histórico. A ficha é montada após o registro. O pedido HTTP mantém o formato atual com ação, motivo, confirmação e revisão.

| Situação | Onde é detectada | Resposta atual a preservar |
|---|---|---|
| Alvo ausente ou ADMIN | AcessoContas.reservar lança AcessoNegado | 403 |
| Alvo igual ao autor | Caso de uso | 403 |
| Vínculo inconsistente ou revisão diferente da reservada | Caso de uso | 409 com orientação para atualizar a ficha |
| Situação já vigente | AcessoContas.aplicar lança TransicaoInvalida | 409 |
| Convite para conta sem convite pendente, recuperação com convite pendente ou conta bloqueada | AcessoContas.aplicar lança TransicaoInvalida | 409 |
| Motivo com menos de 5 caracteres depois de remover espaços | Caso de uso | 409 |
| E-mail ausente ou alterado depois da consulta | Caso de uso | 409 |
| Ficha inexistente na consulta | Consulta da ficha | 404 |
| Falha no envio do e-mail | EntregaEmail | 502, com reversão da conta, das sessões e do token |
| Falha ao gravar o histórico | HistoricoSuporte | Erro interno com a mesma reversão. Um e-mail já aceito pelo SMTP não é desfeito, mas o link perde a validade porque o token não é confirmado. |

**Garantias a testar na AR3.** Duas ações concorrentes com a mesma revisão produzem uma alteração e um conflito. Bloquear, desbloquear e revogar incrementam a revisão e invalidam tokens anteriores. Desbloquear não restaura sessões. Cada ação confirmada tem exatamente um registro de histórico com autor, estado anterior, estado posterior e correlação. Um professor ou aluno recebe 403 em todas as rotas de `/contas`.

**Leitura temporária.** A busca de contas continua como projeção SQL em `suporte.infrastructure`. Ela lê `usuarios`, `student` e `professors` para listar contas com dados mascarados. O consumidor é a tela Contas e suporte. A projeção será retirada na AR6, quando Acadêmico publicar a busca de vínculos. O histórico passa a ser lido somente por HistoricoSuporte.

**Novas arestas esperadas na AR3.** Suporte → Acadêmico e Suporte → Auditoria como ALVO, ambas por contratos. Registre-as em contextos.tsv na mesma revisão que as introduzir.

## Manter o mapa

1. **Novo pacote.** Inclua a entrada em `CONTEXTOS` no teste e nesta tabela. Pacotes de destino como `identidade` e `academico` já estão mapeados.
2. **Aresta nova.** Antes de registrar, verifique se a dependência pode ser invertida por uma porta no módulo consumidor. Se a direção for aceita, registre-a como ALVO com o motivo. Se a aresta for temporária, registre a fase de retirada. A revisão é humana.
3. **Ciclo entre arestas ALVO.** Escolha a aresta que contraria a direção de destino e atribua a ela uma fase de retirada. Se nenhuma das duas direções for adequada, o desenho dos módulos precisa de um ADR.
