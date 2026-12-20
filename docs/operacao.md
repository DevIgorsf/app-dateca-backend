# Central de Operação

Entre como ADMIN em **Operação** e escolha a aplicação e o período. A consulta é atualizada a cada minuto. O horário de coleta indica quando a API preparou o painel. Cada cartão informa o último evento recebido e sua versão. O ambiente é o perfil Spring ativo. Configure DATECA_VERSAO e DATECA_GRAFANA_URL na API e atualize a versão de cada navegador em service/telemetria.ts a cada entrega.

## Interpretar os indicadores

- A API mantém até 20 mil eventos por aplicação em memória. A consulta cobre de 15 minutos a 24 horas e o histórico reinicia com o processo. Em várias réplicas os números são locais. Consulte o Grafana para séries técnicas persistentes.
- Falta de dados não confirma saúde. Compare o último evento com a última verificação sintética. A fila mostra importações em aberto e a tarefa indica a última execução concluída da verificação de provas vencidas. Esses dois valores e as sondas refletem o estado atual, independentemente do período escolhido.
- O p95 usa durações de eventos concluídos, incluindo erros. A API mede rotas e o navegador mede o tempo percebido. Uma ação pode aparecer em ambos. Não some esses totais. Use os UUIDs de operação e requisição para localizar a ocorrência nos registros da API.
- O painel docente inclui o uso do mesmo aplicativo pelo administrador. A importação assíncrona depende da consulta de status pelo navegador. Cancelamento de navegação ou de requisição conta como abandono. Fechar a aba pode deixar um início sem conclusão. Falhas anteriores à execução do código do aplicativo podem não chegar.
- No aluno, retomada é confirmada ao abrir uma tentativa com rascunho salvo. Resultado imediato é confirmado na resposta de envio e resultado posterior na consulta. Falhas de abertura anteriores à identificação do rascunho ficam entre outras requisições. Um gabarito retido não conta como resultado liberado.
- Os eventos enviados a POST /operacao/eventos são públicos para observar o login, limitados a 1 KiB e 600 por minuto por IP. Verifique o efeito de proxies compartilhados. O emissor envia categorias, UUIDs aleatórios, versão e duração, sem texto, URL, token ou dados de formulário. Trate os sinais como não confiáveis. Nunca use essas contagens para liberar acesso, calcular nota ou cobrar.
- Cobrança permanece sem telemetria até existir uma fonte financeira. O alerta de cinco minutos para pagamento sem acesso depende dessa integração.

## Verificações e alertas

A API consulta a saúde local após a inicialização e a cada cinco minutos. Para testar os perfis, reserve contas exclusivas de professor e aluno sem turmas reais e configure os pares DATECA_SONDA_PROFESSOR_LOGIN / DATECA_SONDA_PROFESSOR_SENHA e DATECA_SONDA_ALUNO_LOGIN / DATECA_SONDA_ALUNO_SENHA no ambiente da API. Mantenha as senhas fora do Git. Sem um par completo, a sonda correspondente não executa. O teste autentica, consulta turmas e encerra a sessão. Não publica provas nem cria cobranças. Verifique o acesso externo aos sites separadamente.

Use compose.yaml com compose.monitoring.yaml. Mantenha DATECA_METRICS_TOKEN apenas no servidor e no Prometheus. Consulte as regras em monitoring/alertas.yml e os alertas no Prometheus. O envio externo depende da configuração de um canal de notificação.

| Sinal | Responsável | Procedimento |
|---|---|---|
| Coleta indisponível por 30 segundos | Infraestrutura | Conferir /actuator/health, rede e segredo do coletor. Confirmar o alvo dateca ativo no Prometheus. |
| Duas falhas consecutivas da API | Infraestrutura | Verificar banco, conexões e erros no Grafana. Confirmar recuperação no ciclo seguinte. |
| Duas falhas consecutivas de perfil | Suporte acadêmico | Conferir credenciais isoladas, perfil e acesso às turmas. Verificar retorno a zero no próximo ciclo. |
| Sem verificação recente por 11 minutos | Infraestrutura | Verificar configuração e execução da tarefa. A ausência de sonda não produz sucesso. |
