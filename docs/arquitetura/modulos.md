# AR2 · Módulos, dependências e contratos

[Arquitetura](README.md) · [Contextos](contextos.md) · [Testes](testes.md) · [Roadmap](../roadmap/arquitetura.md) · [Arestas](../../src/test/resources/arquitetura/contextos.tsv)

**AR2 · 20/12/2026.** Este documento registra três decisões. Primeiro, a qual módulo pertence cada pacote. Segundo, quais dependências entre módulos existem no bytecode e quais devem permanecer. Terceiro, quais contratos o primeiro corte implementa. O [teste de arquitetura](../../src/test/java/com/dat/dateca/arquitetura/ArquiteturaTest.java) verifica esse mapa em cada build. A AR2 não moveu classes. As fases AR3 a AR6 implementaram os quatro primeiros cortes, descritos ao final.

## Mapa de módulos

Uma classe pertence ao módulo da entrada mais específica que a cobre. Uma classe de `com.dat.dateca` sem entrada no mapa falha o teste. Um novo pacote exige atualizar o mapa no teste e esta tabela.

| Módulo | Pacote de destino | Origem atual | Responsabilidade |
|---|---|---|---|
| Plataforma | sem pacote próprio | DatecaApplication, infra.config, infra.doc, infra.exception, infra.job, shared, domain.Pagina, HomeController | Configuração, paginação, armazenamento de arquivos e execução única de tarefas. Não depende de módulos de negócio. |
| Comunicação | comunicacao | domain.email | Entrega de e-mail |
| Operação | operacao | operacao | Sinais de uso, métricas da API, sondas e batimento de tarefas |
| Auditoria | auditoria | auditoria, criado na AR3 sobre a tabela suporte_historico | Registro e consulta de ações administrativas |
| Identidade | identidade | domain.user, infra.security, AuthenticationController | Conta, papel, credenciais, sessão, convite e bloqueio administrativo |
| Acadêmico | academico | domain.student, professor, course e seus controllers. A turma já está em academico desde a AR6 | Perfil, matrícula, disciplina e turma |
| Avisos | avisos | domain.notificacao, NotificacaoController | Avisos dentro dos aplicativos |
| Social | social | domain.friendship, FriendshipController | Amizades e bloqueios entre perfis |
| Questões | questoes | domain.question, QuestionController, BancoEditorialController, TaxonomiaController | Banco editorial, correção e taxonomia |
| Avaliações | avaliacoes | exam, domain.prova, domain.simulado, ProvaController, SimuladoController | Publicação, aplicação, tentativa, submissão e simulado |
| Importação | importacao | importacao | Arquivo, extração e rascunho revisável |
| Aprendizado | aprendizado | domain.desempenho, domain.caderno e seus controllers | Desempenho e revisão espaçada |
| Gamificação | gamificacao | domain.gamificacao, domain.ranking e seus controllers | Pontos, metas e ranking |
| Suporte | suporte | suporte, com api, application, domain e infrastructure desde a AR3 | Atendimento administrativo de contas |
| Acesso | acesso | acesso, criado na M4 com api, application, domain e infrastructure | Planos, conta comercial, liberações manuais e diagnóstico de acesso. Mede o consumo lendo os registros dos outros módulos, sem depender deles |

A AR2 divide dois contextos do [mapa de negócio](contextos.md) em módulos separados, porque suas partes ficam em posições diferentes no grafo. **Operação** registra métricas solicitadas por outros módulos e fica na base. **Suporte** coordena ações sobre contas e fica no topo. Juntos, formariam um ciclo com Identidade. **Comunicação** entrega e-mails e não lê dados acadêmicos. **Avisos** recebe conteúdo e destinatários prontos do módulo que conhece o fato. Com Comunicação separada, Identidade pode enviar convites sem depender de Acadêmico.

## Dependências reais

O teste conta pares distintos de classe de origem e tipo de destino entre módulos diferentes. Dependências da Plataforma para um módulo de negócio entram na contagem. Dependências de um módulo para a Plataforma não entram. Os relatórios `target/arquitetura-contextos.tsv` e `target/arquitetura-contextos-detalhe.tsv` são gerados em cada execução.

Na linha de base da AR2, havia 296 referências, partindo de 81 classes e formando 41 arestas. Todas atingiam tipos internos. A tabela mostra essa fotografia. Depois da AR3, há 287 referências a tipos internos. Duas arestas saíram: Identidade → Acadêmico e Operação → Identidade. Duas entraram, ambas por contrato: Suporte → Acadêmico e Suporte → Auditoria. A AR4 retirou Avaliações → Aprendizado e Plataforma → Avaliações. Restavam 39 arestas e 273 referências a tipos internos. A AR5 retirou sete arestas e incluiu duas, ambas por contrato: Avaliações → Avisos e Importação → Questões. Restavam 34 arestas e 161 referências a tipos internos. A AR6 retirou oito arestas e incluiu quatro, todas por contrato: Avisos → Identidade, Gamificação → Avisos, Gamificação → Identidade e Social → Identidade. Restam 30 arestas e 10 referências a tipos internos, todas de Questões para Acadêmico. A fase indica quando a aresta deve deixar de existir. Uma célula sem fase indica uma direção aceita.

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

**Ciclo da linha de base.** Nove módulos formavam um único componente fortemente conexo: Identidade, Operação, Acadêmico, Social, Questões, Avaliações, Importação, Aprendizado e Avisos. Depois da AR3, restam sete: Acadêmico, Social, Questões, Avaliações, Importação, Aprendizado e Avisos. Depois da AR5, restavam seis, sem Importação. Depois da AR6, não há ciclo. Os menores ciclos mostram a origem do problema.

| Ciclo | Referências que o fecham |
|---|---|
| Identidade ↔ Acadêmico · retirado na AR3 | SessionService carregava Student. |
| Identidade ↔ Operação · retirado na AR3 | Sondas reutilizavam DadosTokenJWT. |
| Avaliações ↔ Importação · retirado na AR5 | ExamPublicationService implementava a porta da Importação. EdicaoProvaService alterava Exam e Prova diretamente. |
| Avaliações ↔ Questões · retirado na AR5 | BancoEditorialService, CorrecaoBanco e RevisaoAplicacaoService alteravam provas e submissões. |
| Avaliações ↔ Acadêmico · retirado na AR6 | TurmaService publicava provas. ProvaService consultava Convocacoes. |
| Avaliações ↔ Aprendizado · retirado na AR4 | Simulados e ProvaRepository liam desempenho. Desempenho consome os fatos da prova. |
| Avisos ↔ Acadêmico, Avaliações, Aprendizado e Social · retirado na AR6 | Convocações criavam avisos. AvisosService lia os dados de origem para montar o texto. |
| Questões ↔ Acadêmico · retirado na AR5 | Course mapeava a coleção de questões. Question ainda referencia a disciplina e o professor. |

## Direção de destino

As 30 arestas do inventário estão marcadas como ALVO e formam um grafo sem ciclos. O teste falha se uma aresta ALVO fechar um ciclo. Uma aresta ALVO aceita a direção, mas o acesso deve ocorrer por `<destino>.contracts`. As referências atuais a tipos internos permanecem no inventário de classes com a regra CONTEXTO, marcadas como RETIRAR.

~~~mermaid
flowchart BT
    COM[Comunicação]
    OP[Operação]
    ID[Identidade] --> COM
    ID --> OP
    AV[Avisos] --> ID
    AC[Acadêmico] --> ID
    AC --> AV
    SO[Social] --> AC
    SO --> ID
    QU[Questões] --> AC
    QU --> ID
    AVA[Avaliações] --> QU
    AVA --> AV
    AVA --> SO
    AVA --> AC
    AVA --> ID
    AVA --> OP
    IM[Importação] --> AVA
    IM --> ID
    IM --> QU
    AP[Aprendizado] --> AVA
    AP --> QU
    AP --> AC
    AP --> ID
    GA[Gamificação] --> AP
    GA --> SO
    GA --> AC
    GA --> AV
    GA --> ID
    SU[Suporte] --> ID
    SU --> AC
    SU --> AUD[Auditoria]
~~~

A seta indica dependência de compilação. Fatos publicados, como ProvaRespondidaEvent, ficam no contrato do módulo que os publica. O consumidor depende do publicador. Avisos depende apenas de Identidade: o módulo que produz o fato monta o conteúdo e solicita a entrega. Nenhum módulo de negócio depende da Plataforma no sentido inverso. Cada módulo traduz seus erros na borda HTTP ou usa um erro genérico da Plataforma.

## Retirada das arestas

| Fase | Arestas retiradas | Como retirar | Ciclo restante após a fase |
|---|---|---|---|
| AR3 · Concluída | Identidade → Acadêmico. Operação → Identidade | A recuperação consulta o e-mail por DestinosDeRecuperacao. A sonda usa tipo próprio para a resposta do login. O filtro HTTP usa RegistroOperacao. | Identidade e Operação saíram do ciclo. Restam sete módulos. |
| AR4 · Concluída | Avaliações → Aprendizado. Plataforma → Avaliações | O tópico da questão passou a `ProvaQuestao`. A consulta de provas da turma devolve `ProvaPublicada`. Os erros de prova são traduzidos na própria API. | Sete módulos, sem o ciclo Avaliações ↔ Aprendizado. |
| AR5 · Concluída | Avaliações → Importação. Questões → Avaliações, Importação, Aprendizado e Avisos. Acadêmico → Questões. Plataforma → Importação | Avaliações publica `PublicacaoExames`, consumido por Importação. Reaplicar revisão passou a ser caso de uso de Avaliações. Importação copia questões por `BancoReutilizavel`. Course deixou de mapear questões. | Importação fica fora de ciclos. Os outros seis permanecem. |
| AR6 · Concluída | Acadêmico → Avaliações. Avisos → Acadêmico, Aprendizado, Avaliações e Social. Gamificação → Avaliações. Plataforma → Aprendizado e Social | A aplicação para a turma passou a Avaliações. Avisos recebe destinatário e conteúdo prontos. Os erros comuns ficam em `shared.erro`. | Nenhum ciclo entre módulos. |

Ao concluir uma retirada, apague a linha em [contextos.tsv](../../src/test/resources/arquitetura/contextos.tsv) e as linhas CONTEXTO correspondentes em [legado.tsv](../../src/test/resources/arquitetura/legado.tsv). O teste acusa a aresta obsoleta se ela for mantida no inventário. Desde a AR6, o inventário de arestas contém somente ALVO.

## Primeiro corte · AR3

A AR3 extraiu o fluxo de [Contas e suporte](../suporte.md). O antigo `suporte.ContasController` reunia HTTP, SQL, bloqueio de linha e auditoria. O fluxo agora é dividido por módulo. A URL, os campos do pedido e da resposta e as mensagens de conflito foram mantidos.

| Módulo | Contrato publicado | Implementação |
|---|---|---|
| Identidade | `AcessoContas`, `SituacaoAcesso`, `PedidoAcesso`, `Transicao`, `AcaoAcesso`, `Papel`, `AcessoNegado`, `TransicaoInvalida` | `identidade.application.AcessoContasService`, com as portas `ContasReservaveis` (JPA com bloqueio de escrita) e `EnvioDeLinks` (SessionService) |
| Identidade, como consumidora | `DestinosDeRecuperacao`: e-mail do aluno para a recuperação solicitada na tela de login | `academico.infrastructure.DestinosDeRecuperacaoAlunos` |
| Acadêmico | `VinculosAcademicos`, `VinculoConta`, `PerfilAcademico` | `academico.infrastructure.VinculosAcademicosJdbc` |
| Auditoria | `HistoricoSuporte`, `EventoSuporte`, `EventoRegistrado` | `auditoria.infrastructure.HistoricoSuporteJdbc` |
| Comunicação | `EntregaEmail`, `Email` | `comunicacao.infrastructure.EntregaEmailSmtp` |
| Operação | `RegistroOperacao` | `operacao.Operacao`, usado pelo filtro HTTP e pelo job de tentativas |

~~~java
// identidade.contracts
interface AcessoContas {
    Optional<SituacaoAcesso> consultar(long contaId);
    SituacaoAcesso reservar(long contaId);   // transação obrigatória. Bloqueia a conta até o commit. AcessoNegado se ausente ou ADMIN.
    Transicao aplicar(PedidoAcesso pedido);  // transação obrigatória. Reserva a conta. TransicaoInvalida se a situação não admite a ação.
}
record SituacaoAcesso(long contaId, String login, Papel papel, boolean bloqueada, boolean convitePendente, long revisao) {}
record PedidoAcesso(long contaId, long autorId, AcaoAcesso acao, String destino) {}  // destino só em CONVIDAR e RECUPERAR
record Transicao(SituacaoAcesso anterior, SituacaoAcesso posterior, String efeito) {}
interface DestinosDeRecuperacao { Optional<String> emailDoAluno(String login); }

// academico.contracts
record VinculoConta(String matricula, String email, boolean exclusivo) {}
interface VinculosAcademicos {
    VinculoConta daConta(long contaId, PerfilAcademico perfil);
    Optional<String> emailParaEnvio(long contaId, PerfilAcademico perfil);  // bloqueia o cadastro até o commit
}

// auditoria.contracts
interface HistoricoSuporte {
    void registrar(EventoSuporte evento);    // transação obrigatória. Uma falha reverte a ação.
    List<EventoRegistrado> recentes(long alvo, int limite);
    Optional<String> motivoDoUltimoBloqueio(long alvo);
}

// comunicacao.contracts e operacao.contracts
interface EntregaEmail { void enviar(Email email); }
interface RegistroOperacao { void api(String rota, int status, UUID operacao, UUID requisicao, long ms); void tarefaConcluida(); }
~~~

Os textos de `SituacaoAcesso`, `PedidoAcesso`, `VinculoConta` e `Email` omitem login, destino e conteúdo, para que não sejam registrados por acidente. `PedidoAcesso` não leva o motivo. Identidade registra no log de auditoria apenas ação, autor e alvo.

**Orquestração.** `suporte.application.AtendimentoContas` delimita a transação. Primeiro recusa a ação sobre a própria conta. Depois reserva a conta alvo e confere o vínculo exclusivo, a matrícula igual ao login e a revisão exibida. Em seguida valida o motivo. Para convite e recuperação, compara o e-mail mascarado da ficha com o e-mail bloqueado por `emailParaEnvio`. Só então aplica a ação, registra o histórico e remonta a ficha. As regras sem dependências ficam em `suporte.domain.Atendimento`. `suporte.api.ContasController` traduz as exceções e obtém o autor com `@AuthenticationPrincipal(expression = "id")`. Assim não depende de `User`.

| Situação | Onde é detectada | Resposta |
|---|---|---|
| Alvo ausente ou ADMIN | `AcessoContas.reservar` lança AcessoNegado | 403 |
| Alvo igual ao autor | Caso de uso | 403 |
| Vínculo inconsistente ou revisão diferente da reservada | `Atendimento.conferir` | 409 com orientação para atualizar a ficha |
| Motivo com menos de 5 caracteres depois de remover espaços | `Atendimento.motivo` | 409 |
| E-mail ausente ou alterado depois da consulta | Caso de uso | 409 |
| Situação já vigente. Convite sem cadastro pendente. Recuperação com convite pendente ou conta bloqueada | `AcessoContas.aplicar` lança TransicaoInvalida | 409 |
| Ficha inexistente | Consulta da ficha | 404 |
| Falha no envio do e-mail | SessionService | 502. Conta, revisão e token revertidos. Sem histórico. |
| Falha ao gravar o histórico | HistoricoSuporte | 500. Ação revertida. Um e-mail já aceito pelo SMTP não é desfeito, mas o link perde a validade, porque o token não é confirmado. |

A ficha agora devolve restrição nula quando uma conta bloqueada não tem evento BLOQUEAR no histórico. Antes, a consulta falhava.

**Verificação.** [AcessoContasServiceTest](../../src/test/java/com/dat/dateca/identidade/application/AcessoContasServiceTest.java) cobre as transições sem Spring. Bloquear, desbloquear e revogar incrementam a revisão, e desbloquear não a restaura. [AtendimentoTest](../../src/test/java/com/dat/dateca/suporte/domain/AtendimentoTest.java) cobre máscara, motivo, vínculo e revisão. [AtendimentoContasIntegracaoTest](../../src/test/java/com/dat/dateca/suporte/AtendimentoContasIntegracaoTest.java) usa commits reais e verifica estes casos: duas ações concorrentes com a mesma revisão produzem um 200, um 409 e um único registro; a falha no histórico ou no e-mail reverte a ação; ADMIN, a própria conta e conta inexistente recebem 403; professor e aluno recebem 403 em todas as rotas; e a ficha registra autor, estados, correlação e e-mail mascarado. Os testes de [permissões](../../src/test/java/com/dat/dateca/infra/security/PermissoesIntegracaoTest.java) continuam verificando a invalidação das sessões anteriores e o convite ao perfil vinculado.

**Leitura temporária.** A busca e a ficha usam a projeção `suporte.infrastructure.BuscaContasSql`. Ela lê `usuarios`, `student` e `professors` para listar contas com dados mascarados. O consumidor é a tela Contas e suporte. A retirada, prevista para a AR6, foi reprogramada para a AR10. Ver [quarto corte](#quarto-corte--ar6). O histórico é lido somente por HistoricoSuporte.

**Adiado.** `ContaAutenticada`, que substituirá `User` como autor nos demais módulos, foi publicada na AR4 com o primeiro consumidor. `ProfessorService` chamava SessionService para enviar o convite do cadastro. A AR6 trocou essa referência pelo contrato `CadastroDeContas`.

## Segundo corte · AR4

A AR4 separou os casos de uso da tentativa de prova. Antes, `ProvaService` reunia edição, listagem, ranking, abertura, rascunho, envio, correção, resultado e envio automático. As rotas, os corpos e as mensagens foram mantidos.

| Camada | Classe | Responsabilidade |
|---|---|---|
| API | `avaliacoes.api.TentativaProvaController` | Abrir, iniciar, salvar rascunho, enviar e consultar o resultado. Recebe `ContaAutenticada` e resolve o aluno por `AlunosDaConta`. |
| API | `avaliacoes.api.ErrosAvaliacoes` | Traduz os erros de prova e simulado: 400, 403, 404 e 409. A Plataforma deixou de conhecer esses tipos. |
| Aplicação | `avaliacoes.application.TentativasProva` | Delimita a transação, bloqueia a prova, confere visibilidade, versão e prazo e publica `ProvaRespondidaEvent`. A porta `RegistroTentativas` isola a persistência. |
| Domínio | `ProvaTentativa`, `CorrecaoProva`, `Prova.exigirVisivelPara` | A tentativa recusa rascunho depois do prazo e um segundo envio. O envio automático só ocorre depois do prazo. A correção traduz a ordem embaralhada e aplica o peso da prova. |
| Infraestrutura | `RegistroTentativasJpa`, `ProvasPublicadasJpa`, `TentativasVencidasJob` | Adaptadores JPA e a tarefa agendada. |

| Contrato novo | Publicado por | Consumidores |
|---|---|---|
| `ContaAutenticada(contaId, papel)` | Identidade. `ContaAutenticadaResolver` o injeta em parâmetros de controller. | Avaliações |
| `AlunosDaConta`, `ConvocacoesDoAluno` | Acadêmico. O segundo voltou a ser interno de Avaliações na AR6. | Avaliações |
| `Amizades` | Social | Avaliações |
| `ComentariosEditoriais` | Questões | Avaliações |
| `ProvasPublicadas`, `ProvaPublicada` | Avaliações | Aprendizado, no filtro de provas da turma |

**Arestas retiradas.** Avaliações → Aprendizado saiu sem a porta prevista na AR2. O simulado consultava `DesempenhoQuestao` apenas para obter o tópico da questão. Essa regra pertence a `ProvaQuestao.topico()`, e Desempenho passa a delegar a ela. A consulta de provas da turma devolvia um DTO de Desempenho. Agora devolve `ProvaPublicada`, e Aprendizado faz a conversão. Plataforma → Avaliações saiu com a tradução dos erros na própria API. O fuso dos alunos passou para `shared.tempo.Fuso`, e o domínio deixou de ler `ClockConfig`.

**Verificação.** [ProvaTentativaTest](../../src/test/java/com/dat/dateca/domain/prova/ProvaTentativaTest.java) cobre os limites do prazo. Um rascunho no último instante da tolerância é aceito. Um nanossegundo depois, é recusado. Também verifica que o envio ocorre uma única vez e que o envio automático exige prazo vencido. [CorrecaoProvaTest](../../src/test/java/com/dat/dateca/domain/prova/CorrecaoProvaTest.java) cobre alternativas embaralhadas, peso, respostas inválidas e filtragem do rascunho. [TentativaProvaIntegracaoTest](../../src/test/java/com/dat/dateca/avaliacoes/TentativaProvaIntegracaoTest.java) usa commits reais. Dois envios simultâneos produzem um 200, um 409 e uma única submissão. No modo prova, a nota e o gabarito ficam ocultos até o encerramento e aparecem depois dele. Professor recebe 403 ao enviar. Outro aluno recebe 404 ao consultar o resultado. Os testes de integração anteriores de prova e simulado passaram a chamar os novos casos de uso. Como prova negativa, a leitura da prova sem bloqueio de escrita em RegistroTentativasJpa fez o teste de envio concorrente falhar. Com o bloqueio restaurado, ele voltou a passar.

**Reprogramado.** O inventário ainda tinha 41 referências CONTEXTO marcadas para a AR4. As 4 de visibilidade em ProvaService foram retiradas com `Amizades` e `ConvocacoesDoAluno`. As 27 que dependem de `PointsEnum`, do banco editorial ou da importação passaram para a AR5, que publica os contratos de Questões. As 10 que usam `Student`, `StudentService` e `User` na edição de provas e no simulado passaram para a AR6, com a migração de Acadêmico. As regras DOM_BANCO, DOM_SPRING e DOM_CAMADA de AR3 e AR4 tratam do mapeamento JPA e das anotações Spring no domínio legado. Nenhuma fase de módulo prevê separar o modelo de persistência. Essas 158 ocorrências foram reprogramadas para a AR10, que revisa as exceções. A referência de ProfessorService a SessionService segue para a AR6, como já previsto.

## Terceiro corte · AR5

A AR5 separou Importação, Questões e Avaliações por contratos. As rotas, os corpos e os códigos de resposta foram mantidos. Importação e Questões não acessam mais classes internas de Avaliações.

| Contrato | Definido em | Implementado por | Uso |
|---|---|---|---|
| `PublicacaoExames` | Avaliações | `exam.application.ExamPublicationService` | Importação publica, cria versões e bloqueia a prova ou o exame antes de alterar. |
| `QuestoesDeProva` | Questões | `avaliacoes.infrastructure.QuestoesDeProvaJpa` | Quiz, relato de erro e reuso de questões que pertencem a provas. |
| `BancoReutilizavel` | Questões | `questoes.infrastructure.BancoReutilizavelEditorial` | Importação copia uma questão do banco para o rascunho. A montagem de prova confere o acesso às questões. |
| `QuestoesAvulsas`, `Classificacoes` | Questões | Adaptadores em `questoes.infrastructure` | Montagem de prova e simulado. |
| `SegmentosDoBanco` | Questões | `questoes.application.GestaoDeSegmentos` | Avaliações e Importação conferem o segmento da prova e quais segmentos já foram liberados. |
| `PointsEnum`, `OrigemQuestao` | Questões | Enums do contrato | Dificuldade e origem, usadas por Avaliações. |
| `CorrecaoDeDesempenho` | Avaliações | `aprendizado.infrastructure.CorrecaoDeDesempenhoJpa` | Reaplicar a revisão no desempenho e no caderno. |
| `EnvioAvisos` | Avisos | `avisos.infrastructure.EnvioAvisosNotificacoes` | Aviso de revisão publicada. |

`QuestoesDeProva` e `CorrecaoDeDesempenho` são definidos por quem consome e implementados pelo dono dos dados. Assim, a dependência segue a direção do mapa.

**O que mudou de lugar.** `RevisaoAplicacaoService` passou a `avaliacoes.application.RevisaoAplicacao`, com o SQL em `RegistroRevisoesSql`. `CorrecaoBanco` passou à porta `CorrecoesPublicadas`. A cópia do banco para o rascunho passou a `importacao.application.ReusoDeQuestoes`. A rota `POST /exames/{id}/atividade` é atendida por Importação, que conhece o rascunho original. Cada módulo traduz os próprios erros: `ErrosImportacao` e `ErrosQuestoes` se somam a `ErrosAvaliacoes`. A conversão JSON da dificuldade ficou em `PointsEnumJson`, porque o contrato não depende de Jackson. `Course` não mapeia mais a coleção de questões, que não tinha uso. Os casos de uso de Importação acessam a persistência pela porta `ImportJobs`, e os de publicação, por `AcervoExames`.

**Diferenças visíveis.** Um professor ou aluno sem acesso ao catálogo de taxonomia recebe o mesmo 403 com um texto que cita o banco de questões, e não a prova. A cópia de questão para uma importação ou prova inexistente continua respondendo 404 e agora traz uma mensagem.

**Verificação.** [ReusoDeQuestoesIntegracaoTest](../../src/test/java/com/dat/dateca/importacao/ReusoDeQuestoesIntegracaoTest.java) cobre os itens de preservação. A cópia mantém texto-base, alternativas, gabarito, classificação e imagem, e a questão original não muda. A imagem embutida de uma questão avulsa é gravada no armazenamento. O PDF original continua acessível depois da publicação e de uma nova versão. A nova versão mantém o criador e o importador, mesmo quando um administrador a publica. Banco alheio e rascunho alheio recebem 403, e versão substituída recebe 409. [ProvaImportadaTest](../../src/test/java/com/dat/dateca/ProvaImportadaTest.java) continua cobrindo o histórico de versões, tentativas e rankings. [TurmaIntegracaoTest](../../src/test/java/com/dat/dateca/domain/prova/TurmaIntegracaoTest.java) cobre o recálculo de notas, desempenho, caderno e avisos. [QuizTest](../../src/test/java/com/dat/dateca/QuizTest.java) supõe um banco sem questões e falha no banco de desenvolvimento. Na AR5, ele passou em um MySQL 8.4 vazio.

**Leituras SQL diretas.** O teste de arquitetura não interpreta SQL. `QuestaoBancoService` e `BancoEditorialService` ainda consultam as tabelas de prova, turma e desempenho para listar o banco e a fila. `TaxonomiaService` conta respostas em `desempenho_questao`. `RegistroRevisoesSql` lê e conclui `questao_revisao`, que pertence a Questões. São dependências entre módulos no banco de dados. Elas permanecem depois da AR5 e devem ser avaliadas na AR10.

**Reprogramado.** As 31 referências CONTEXTO restantes usam `User`, `Student`, `Professor` e `Course` e passaram para a AR6, com Acadêmico. As 172 ocorrências de persistência e Spring que restavam passaram para a AR10: 167 no domínio legado e 5 na paginação Spring Data de `/exames`, cuja troca mudaria o corpo da resposta usado pelo painel.

## Quarto corte · AR6

A AR6 separou turma, aplicação, desempenho, gamificação e avisos por contratos. O ciclo entre módulos acabou. As rotas e os corpos foram mantidos.

| Contrato novo | Definido em | Implementado por | Uso |
|---|---|---|---|
| `Turmas`, `TurmaDocente`, `AlunoDaTurma`, `MovimentoDaTurma` | Acadêmico | `academico.application.GestaoDeTurmas`, com a porta `RegistroTurmas` e o SQL em `RegistroTurmasSql` | Avaliações reserva a turma com bloqueio de linha e confere docente e matrícula antes de aplicar. |
| `PerfisDeAlunos`, `PerfilAluno` | Acadêmico | `PerfisDeAlunosJpa` | Nome e perfil do aluno em amizades, ranking, relatórios e avisos. |
| `PontuacaoDeAlunos` | Acadêmico | `PerfisDeAlunosJpa` | Quiz credita pontos na transação da resposta. Gamificação consulta o ranking geral. |
| `CadastroDeContas` | Identidade | `CadastroDeContasJpa` | Acadêmico cria a conta do aluno e solicita o convite do professor. |
| `EntregasDeProva`, `QuestoesAplicadas`, `SimuladoFinalizadoEvent` | Avaliações | Adaptadores em `avaliacoes.infrastructure` | Aprendizado registra desempenho e caderno a partir da entrega. |
| `QuestaoQuizRespondidaEvent` | Questões | Publicado pelo quiz | Aprendizado registra a resposta avulsa. |
| `DesempenhoRegistrado`, `EstudoDoAluno` | Aprendizado | `EstudoDoAlunoJpa` | Gamificação calcula metas, conquistas e ranking semanal. |
| `DestinatarioDaConta` | Avisos | `academico.infrastructure.DestinatarioDaContaAlunos` | Traduz a conta autenticada no aluno que recebe os avisos. |

**O que mudou de lugar.** O antigo `TurmaService` foi dividido. `academico.application.GestaoDeTurmas` cuida de turma, convite e matrícula. `avaliacoes.application.AplicacaoTurma` publica a prova para a turma, convoca e dispensa. `GET /turmas/{id}` e `GET /turmas/minhas` são atendidos por Avaliações, porque reúnem turma e provas. `ConvocacoesDoAluno`, publicado por Acadêmico na AR4, voltou a ser interno de Avaliações, que é dona das convocações. `AvisosService` e `NotificacaoListener` saíram. Avaliações monta os avisos de prova, prazo e convocação em `AvisosDeProva`. Gamificação monta o de superação semanal em `SuperacaoSemanal`. Avisos recebe conteúdo e destinatários prontos. Os erros comuns ficam em `shared.erro`, e `GlobalExceptions` não conhece mais tipos de negócio. Aviso posterior ao commit usa `infra.job.AposCommit`, que abre uma transação própria e registra a falha no log.

**Contagem única.** O envio da prova bloqueia a prova e aceita uma submissão por aluno. Desempenho ignora uma submissão já registrada. `DesempenhoRegistrado` só é publicado depois que o caderno foi atualizado. Avisos usam a chave de deduplicação.

**Diferenças visíveis.** Uma conta sem perfil de aluno recebia 500 ao abrir amizades ou o ranking e ao criar uma prova pela rota do aluno. Agora recebe 403 com mensagem.

**Verificação.** [TurmasIsoladasIntegracaoTest](../../src/test/java/com/dat/dateca/avaliacoes/TurmasIsoladasIntegracaoTest.java) usa a API com commits reais. No primeiro teste há duas turmas de docentes diferentes. O docente de uma recebe 403 em consultas e alterações da outra, inclusive ao partir da própria turma, e o estado da turma alheia não muda. A aluna só vê a turma, as provas e os avisos dela. No segundo, quatro envios simultâneos produzem um 200 e três 409. Há uma entrega, uma linha de desempenho por questão, um erro no caderno e um aviso por fato. Reenviar o mesmo evento duas vezes não altera entregas, pontuação, desempenho, caderno, conquistas ou avisos. Como prova negativa, retirar a verificação de submissão já registrada em `DesempenhoService` fez o segundo teste falhar, e retirar o filtro por docente em `RegistroTurmasSql` fez o primeiro falhar. As duas alterações foram desfeitas. O [QuizTest](../../src/test/java/com/dat/dateca/QuizTest.java) passou em um MySQL 8.4 vazio.

**Leituras SQL diretas.** Além das registradas na AR5, `RegistroRevisoesSql` consulta `turma` e `student`, e o envio de avisos a todos os alunos lê `student`. O teste de arquitetura não as detecta. A AR10 deve avaliá-las.

**Reprogramado.** As 10 referências a tipos internos que restam estão em Questões: `Question` e classes vizinhas mapeiam `Course` e `Professor` por JPA. Retirá-las exige separar o modelo persistente, trabalho da AR10. As 460 ocorrências de persistência, paginação e Spring também ficaram na AR10. A projeção `BuscaContasSql`, prevista para sair na AR6, permanece. A busca combina login, nome e matrícula com paginação, e dividi-la por contratos exigiria paginar em memória.

## Revisão final · AR10

O [ADR 0006](adr/0006-excecoes.md) aceitou 460 exceções de classe e as leituras SQL entre módulos. As pendências dos cortes anteriores ficaram assim:

| Pendência | Resultado |
|---|---|
| Relatos de questão lidos e concluídos por Avaliações | Retirada. `RelatosDeQuestao`, de Questões, é implementado por `RelatosDeQuestaoSql`. `PerfisDeAlunos.alunoVinculado` localiza o aluno que relatou. |
| Buscas do banco editorial, fila de relatos e contagem da taxonomia | Leitura aceita e registrada |
| `BuscaContasSql` | Leitura aceita e registrada |
| Aviso a todos os alunos lê `student` | Leitura aceita e registrada |
| `Question` mapeia `Course` e `Professor` | RETIRAR na próxima mudança do modelo de Questões |

## Manter o mapa

1. **Novo pacote.** Inclua a entrada em `CONTEXTOS` no teste e nesta tabela. Pacotes de destino como `identidade` e `academico` já estão mapeados.
2. **Aresta nova.** Antes de registrar, verifique se a dependência pode ser invertida por uma porta no módulo consumidor. Se a direção for aceita, registre-a como ALVO com o motivo. Se a aresta for temporária, registre-a como RETIRAR. A revisão é humana.
3. **Ciclo entre arestas ALVO.** Escolha a aresta que contraria a direção de destino e marque-a como RETIRAR. Se nenhuma das duas direções for adequada, o desenho dos módulos precisa de um ADR.
