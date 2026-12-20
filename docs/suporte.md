# Contas e suporte

Acesse **Contas e suporte** com um administrador. A pesquisa aceita o ID numérico de uma conta, a matrícula ou o e-mail completo. A lista exibe apenas parte da matrícula e do endereço. Se um número corresponder tanto a um ID quanto à matrícula de outra pessoa, confira o perfil e o identificador antes de agir. A lista exclui administradores.

## Atender uma solicitação

1. Identifique a conta e confira se há vínculo acadêmico consistente. Se houver divergência, encaminhe para revisão cadastral. Não deduza um vínculo a partir de nome ou e-mail.
2. Consulte a situação administrativa e o histórico. O painel mostra os últimos 50 eventos de suporte. Uma conta ativa permite autenticação, mas o acesso a turmas e provas também depende dos vínculos.
3. Selecione a ação, informe o motivo em 5 a 300 caracteres e confirme. Use o número do atendimento quando disponível. Não inclua senha, link de acesso ou dados financeiros no motivo.
4. Verifique o registro com o identificador da requisição. Em caso de erro, atualize a ficha e confira o histórico antes de repetir uma ação.

| Ação | Efeito |
|---|---|
| Bloquear | Impede o login e invalida sessões e links existentes. Preserva o perfil e os dados acadêmicos. |
| Desbloquear | Remove a restrição administrativa. É preciso entrar novamente. Para cadastro pendente, reenvie o convite. |
| Revogar sessões | Invalida tokens e links anteriores sem impedir novo login. |
| Reenviar convite | Exclusivo de cadastro pendente. O novo link substitui o anterior e expira em 24 horas. |
| Enviar recuperação | Envia um link de uso único válido por 15 minutos ao endereço cadastrado. A troca de senha encerra as sessões existentes. |

## Implantação

Aplique a migração Flyway V25 antes de usar a ficha. Configure DATECA_ADMIN_URL para a origem do painel docente e DATECA_CLIENT_URL para a origem do aplicativo do aluno, sem barra final. Use HTTPS em produção e configure o SMTP. Os links transportam o token no fragmento da URL. O servidor persiste o resumo do token. Falha de envio durante o cadastro reverte a criação. A aceitação pelo SMTP não garante entrega na caixa de entrada.

## Cobrança

A ficha ainda não consulta planos, faturas ou pagamentos. Não solicite senhas, não peça novo pagamento e não use o desbloqueio administrativo como confirmação financeira. Encaminhe divergências ao responsável financeiro até a integração das assinaturas.
