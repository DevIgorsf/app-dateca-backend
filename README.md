# DATECA · API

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
DATECA_FLYWAY_ENABLED=true sh mvnw -B verify
~~~

O teste manual de comparação de IA exige RUN_VISION_COMPARISON=true e credenciais externas. A suíte normal não precisa delas.

## Bancos existentes e produção

O Compose habilita o Flyway para bancos novos. As migrações V1 a V3 cobrem amizades, importações e exames. As demais tabelas ainda dependem de Hibernate update. Fora do Compose, habilite DATECA_FLYWAY_ENABLED=true apenas após conferir o histórico e as tabelas existentes. Antes de migrar dados antigos, faça backup e ensaie em uma cópia. Não aplique V1 a V3 sobre tabelas já existentes. DATECA_DDL_AUTO controla o modo do Hibernate.

A imagem usa o perfil prod. Defina DATABASE_HOST, DATABASE_PORT, DATABASE_NAME, DATABASE_USER, DATABASE_PASSWORD, JWT_SECRET, SPRING_MAIL_USERNAME e SPRING_MAIL_PASSWORD. Monte armazenamento persistente em /app/dateca-storage. Substitua credenciais antigas antes de publicar.

## Provas importadas

A revisão permite criar também uma atividade para os alunos. O POST /importacao/provas/{jobId}/publicar recebe o campo booleano paraAlunos. Sem essa opção, preserva a publicação apenas no acervo de exames. Com a opção, retorna examId e provaId na mesma transação. Questões anuladas ficam apenas no acervo. A atividade pública usa dificuldade média, exige gabarito e aceita de duas a cinco alternativas identificadas de A a E. Exames antigos não são publicados retroativamente.

No cliente, acesse Minhas provas e depois Ver provas disponíveis com outra conta de aluno. O participante responde uma vez e vê correção e ranking após o envio.

## Sessão, recuperação de senha e auditoria

Aplique a migração Flyway V15 antes de subir a API com validação de esquema. Atualize os dois aplicativos junto com a API. Os tokens anteriores deixam de ser aceitos e os usuários precisam entrar novamente.

O login devolve `token` (JWT de 30 minutos) e `refreshToken` (aleatório e de uso único). Os aplicativos mantêm ambos no sessionStorage da aba. Nos dois minutos finais, uma requisição à API ou a ação Renovar envia `{"refreshToken":"..."}` para `POST /login/refresh` e substitui o par. O prazo máximo de renovação é de sete dias desde o login. Sem renovação, o aplicativo encerra a sessão ao expirar o JWT. `POST /login/logout` recebe o mesmo formato e revoga a renovação. Um JWT já emitido pode continuar válido até expirar. Alterar a senha invalida os dois tipos de token.

Para recuperar a senha, configure `DATECA_CLIENT_URL` com a origem HTTPS pública do aplicativo do aluno, sem barra final, e configure `SPRING_MAIL_USERNAME` e `SPRING_MAIL_PASSWORD` (no Compose, use as variáveis com prefixo DATECA_). O servidor web deve encaminhar `/recuperar-senha` ao Angular. O endereço local padrão é http://localhost:4200. O pedido em `POST /login/recuperar` recebe `login` (matrícula) e responde 202 para matrículas válidas, inclusive desconhecidas. O link enviado ao e-mail cadastrado vale 15 minutos. `POST /login/redefinir` recebe `token` e `password` (mínimo de 12 caracteres e máximo de 72 bytes).

As cotas usam o IP remoto e janelas fixas de 15 minutos compartilhadas no MySQL. São 10 requisições por rota para login e redefinição e 5 por rota para cadastro e solicitação de link. Todas as tentativas contam. A resposta 429 inclui Retry-After em segundos. Atrás de um proxy configure o servidor para aceitar o endereço original apenas de proxies confiáveis. Caso contrário os clientes podem compartilhar a cota do proxy.

O logger `dateca.audit` emite alterações, falhas HTTP e eventos de autenticação na saída da aplicação. Para consultar no Compose, use `docker compose logs api | grep dateca.audit`. Os registros HTTP incluem ID e perfil quando autenticado, IP, método, rota, ID de destino quando disponível e status. Não incluem corpo, query string nem credenciais. Restrinja o acesso aos logs e configure retenção no coletor do ambiente.
