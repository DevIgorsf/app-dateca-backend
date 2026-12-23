# DATECA · API

[Arquitetura do DATECA](docs/arquitetura/README.md) · [Roadmap de arquitetura](docs/roadmap/arquitetura.md)

API de exercícios, provas, importação de PDFs e ranking. Usa Java 25, Spring Boot 4.1 e MySQL 8.4.

## Ambiente novo com Docker Compose

No diretório do backend, crie um arquivo .env a partir de .env.example. Preencha DATECA_DATABASE_PASSWORD e DATECA_JWT_SECRET com valores independentes. O prefixo DATECA_ evita que variáveis globais do Windows sobrescrevam os dados do projeto. Para atualizar um .env antigo, acrescente DATECA_ aos nomes conforme .env.example e preserve os valores. Use um usuário MySQL comum, como dateca. Em Bash, para criar o arquivo apenas se ainda não existir, execute

~~~bash
if [ ! -e .env ]; then
  (umask 077
   printf 'DATECA_DATABASE_PASSWORD=%s\nDATECA_JWT_SECRET=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 32)" > .env)
fi
docker compose up --build -d
docker compose logs -f api
~~~

A API fica em http://localhost:8080 e a saúde em http://localhost:8080/actuator/health. O Compose usa o perfil dev. O MySQL aceita conexões locais em `127.0.0.1:3307` e atende a API em `db:3306` na rede do Compose. No VS Code, selecione MySQL, use `dateca` como usuário e banco padrão e informe a senha `DATECA_DATABASE_PASSWORD` do arquivo `.env`. Para mudar a porta do Windows, defina `DATECA_DB_PORT` no mesmo arquivo. Os volumes mysql e arquivos persistem entre reinícios. Use docker compose down para parar sem apagar os volumes. A primeira execução não cadastra usuários. Cadastre um aluno pelo cliente. O POST /aluno/cadastrar exige o campo password com pelo menos 12 caracteres e até 72 bytes. O cadastro não usa SMTP. As senhas das contas antigas permanecem inalteradas.

Para e-mail, defina DATECA_SPRING_MAIL_USERNAME e DATECA_SPRING_MAIL_PASSWORD. Em desenvolvimento, ative DATECA_MAIL_HEALTH_ENABLED=true para incluir o SMTP no indicador de saúde. Para importar PDFs no perfil dev, disponibilize o Ollama com o modelo minicpm-v na porta 11434 do host. O perfil dev,local tem comportamento diferente e pode enviar páginas escaneadas à Anthropic. Confira application-local.properties antes de usá-lo.

## Execução sem Docker

Use um MySQL dedicado e exporte DATABASE_USER, DATABASE_PASSWORD e JWT_SECRET. Os padrões de desenvolvimento são localhost, porta 3306 e banco dateca. Para mudar, defina DATABASE_HOST, DATABASE_PORT e DATABASE_NAME. O Maven não lê .env automaticamente.

~~~bash
sh mvnw spring-boot:run
~~~

Para testes, use um banco descartável **separado**. O teste de contexto inicializa o esquema. Com as variáveis apontando para esse banco, execute

~~~bash
DATECA_FLYWAY_ENABLED=true DATECA_DDL_AUTO=validate sh mvnw -B verify
~~~

O teste manual de comparação de IA exige RUN_VISION_COMPARISON=true e credenciais externas. A suíte normal não precisa delas.

## Bancos existentes e produção

As migrações criam o esquema inteiro. A V12 cria as tabelas que antes só o Hibernate criava, com IF NOT EXISTS: onde elas já existem, só alarga quatro colunas de texto para o tamanho das entidades. O Compose e o CI usam o Flyway com DATECA_DDL_AUTO=validate: o Hibernate só confere se as entidades batem com o banco, e a aplicação não sobe se houver diferença. Por isso, toda mudança de entidade precisa de uma nova migration.

Fora do Compose o Flyway continua desligado por padrão e o Hibernate usa update. Para ligar o Flyway num banco que ainda não tem o histórico dele, faça backup e ensaie numa cópia antes: as migrações V1 a V4 não podem rodar sobre tabelas que já existem.

A imagem usa o perfil prod. Defina DATABASE_HOST, DATABASE_PORT, DATABASE_NAME, DATABASE_USER, DATABASE_PASSWORD, JWT_SECRET, SPRING_MAIL_USERNAME e SPRING_MAIL_PASSWORD. Monte armazenamento persistente em /app/dateca-storage. Substitua credenciais antigas antes de publicar.

## Provas importadas

A revisão permite criar também uma atividade para os alunos. O POST /importacao/provas/{jobId}/publicar recebe o campo booleano paraAlunos. Sem essa opção, preserva a publicação apenas no acervo de exames. Com a opção, retorna examId e provaId na mesma transação. Questões anuladas ficam apenas no acervo. A atividade pública usa dificuldade média, exige gabarito e aceita de duas a cinco alternativas identificadas de A a E. Exames antigos não são publicados retroativamente.

No cliente, acesse Minhas provas e depois Ver provas disponíveis com outra conta de aluno. O participante responde uma vez e vê correção e ranking após o envio.

## Monitoramento local

Para ativar a coleta, preencha `DATECA_METRICS_TOKEN` e `DATECA_GRAFANA_PASSWORD` em `.env`. Use dois valores independentes, por exemplo com duas execuções de `openssl rand -hex 32`. Não versione esse arquivo. Inicie a pilha com

```bash
docker compose -f compose.yaml -f compose.monitoring.yaml up -d --build
```

O [Grafana](http://localhost:3000/d/dateca-api) usa o login `admin` e a senha definida na primeira inicialização do volume. O painel mostra a disponibilidade da coleta, o tráfego, a latência p95, os erros 5xx, o heap da JVM e as conexões ativas. Os gráficos de taxa precisam de ao menos duas coletas. O [Prometheus](http://localhost:9090/targets) consulta a API a cada 15 segundos. Confira se `up{job="dateca"}` vale 1. As portas ficam restritas ao computador local e são configuráveis por `DATECA_GRAFANA_PORT` e `DATECA_PROMETHEUS_PORT`.

A rota `GET /actuator/prometheus` exige o cabeçalho `X-Dateca-Metrics` com o segredo de coleta. Sem o segredo na API, a rota fica fechada. O Compose fornece o segredo ao Prometheus por arquivo. Para manter a coleta nas próximas inicializações, inclua os dois arquivos Compose.

## Listagens do painel

Os GETs de `/aluno`, `/professor`, `/materia`, `/questao` e `/questao/banco` retornam `content`, `number`, `size` e `totalElements`. Use `page` a partir de zero, `size` de 1 a 100 e `sort` no formato `name,asc`. O banco recebe também `busca`, `materia`, `dificuldade`, `origem` e `acervo` (`OFICIAL` ou `PROPRIA`). Retorna as matérias e a contagem sem filtros dentro do escopo autorizado. Para sortear uma amostra, use `sort=sorteio,asc&page=0`. O seletor de professores usa `/professor/opcoes` com apenas os IDs e nomes.

## Montagem de provas

Em **Questões → Montar prova**, o professor pode selecionar questões de várias páginas ou sortear entre os resultados filtrados. O sorteio substitui a seleção. Confira a ordem, o título, a disciplina, a dificuldade e as datas antes de publicar. A duração é opcional. Para adiar a divulgação das notas e do gabarito é preciso definir o encerramento. A publicação disponibiliza a prova a todos os alunos no período escolhido, no horário de Brasília.

O POST `/prova/montar` recebe as referências `origem` e `id` de até 100 questões em ordem. O servidor busca os enunciados e gabaritos e confere o acesso a cada questão. O professor pode usar o banco oficial e as próprias questões. O administrador pode usar todas, exceto as de um segmento ainda em rascunho. Quando `embaralharAlternativas` está ativo, cada aluno vê uma ordem estável por questão. O rascunho e o resultado usam as letras exibidas ao aluno. A submissão salva as letras originais para a análise por alternativa.

O GET `/prova/professor` lista só as provas de que o professor autenticado é autor: as montadas e as importadas por ele, com origem, turma da aplicação, situação, versão, período, questões, entregas, tentativas em andamento e relatos de alunos ainda sem parecer. A rota é exclusiva de PROFESSOR. A lista de todas as provas continua em `/prova/admin`, só para a administração. No painel, a tela **Minhas provas** filtra essa lista por busca, origem, turma, período, situação e versão, e a área do professor abre na agenda: provas em andamento, próximas aplicações, encerradas com relatos pendentes e rascunhos.

O GET `/prova/professor/{id}/composicao` devolve as questões e os dados de uma prova montada pelo próprio professor, para o montador publicar uma cópia (botão **Duplicar**). Datas e destinatários não são copiados. O editor de versões em `/prova/admin/{id}/edicao` também atende o PROFESSOR autor da prova importada. Outro professor recebe 403 nessas rotas, como na impressão e no relatório. Publicar a edição cria a versão seguinte e preserva as tentativas, as respostas e os rankings da anterior.


## Sessão, recuperação de senha e auditoria

Aplique a migração Flyway V15 antes de subir a API com validação de esquema. Atualize os dois aplicativos junto com a API. Os tokens anteriores deixam de ser aceitos e os usuários precisam entrar novamente.

O login devolve `token` (JWT de 30 minutos) e `refreshToken` (aleatório e de uso único). Os aplicativos mantêm ambos no sessionStorage da aba. Nos dois minutos finais, uma requisição à API ou a ação Renovar envia `{"refreshToken":"..."}` para `POST /login/refresh` e substitui o par. O prazo máximo de renovação é de sete dias desde o login. Sem renovação, o aplicativo encerra a sessão ao expirar o JWT. `POST /login/logout` recebe o mesmo formato e revoga a renovação. Um JWT já emitido pode continuar válido até expirar. Alterar a senha invalida os dois tipos de token.

Para recuperar a senha, configure `DATECA_CLIENT_URL` com a origem HTTPS pública do aplicativo do aluno, sem barra final, e configure `SPRING_MAIL_USERNAME` e `SPRING_MAIL_PASSWORD` (no Compose, use as variáveis com prefixo DATECA_). O servidor web deve encaminhar `/recuperar-senha` ao Angular. O endereço local padrão é http://localhost:4200. O pedido em `POST /login/recuperar` recebe `login` (matrícula) e responde 202 para matrículas válidas, inclusive desconhecidas. O link enviado ao e-mail cadastrado vale 15 minutos. `POST /login/redefinir` recebe `token` e `password` (mínimo de 12 caracteres e máximo de 72 bytes).

As cotas usam o IP remoto e janelas fixas de 15 minutos compartilhadas no MySQL. São 10 requisições por rota para login e redefinição e 5 por rota para cadastro e solicitação de link. Todas as tentativas contam. A resposta 429 inclui Retry-After em segundos. Atrás de um proxy configure o servidor para aceitar o endereço original apenas de proxies confiáveis. Caso contrário os clientes podem compartilhar a cota do proxy.

O logger `dateca.audit` emite alterações, falhas HTTP e eventos de autenticação na saída da aplicação. Para consultar no Compose, use `docker compose logs api | grep dateca.audit`. Os registros HTTP incluem ID e perfil quando autenticado, IP, método, rota, ID de destino quando disponível e status. Não incluem corpo, query string nem credenciais. Restrinja o acesso aos logs e configure retenção no coletor do ambiente.
