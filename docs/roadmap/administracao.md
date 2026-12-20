# Administração | Operação das duas aplicações

[Mapa geral](README.md) · [Assinaturas e cobrança](cobranca.md)

**Recomendação de arquitetura.** Criar um espaço de operação exclusivo do ADMIN no painel atual. Separar navegação, rotas e autorização da área docente. Manter a API compartilhada e o Grafana para diagnóstico técnico. Reavaliar um terceiro frontend quando isolamento de rede, implantação independente ou uma equipe operacional própria justificarem o custo.

## O que já existe

O dashboard administrativo mostra totais de matérias, professores, alunos e questões, além de acertos e erros. O [painel técnico](../../monitoring/grafana/dashboards/dateca.json) acompanha coleta, volume, latência p95, erros HTTP 5xx, heap e conexões. Há auditoria de operações no filtro de segurança, tarefas agendadas e controle de sessão. Essas informações não demonstram, sozinhas, se o aluno conseguiu entregar a prova ou se um pagamento liberou o plano.

## D1 · Saúde e jornadas

**Disponível em 20/12/2026.** O ADMIN pode abrir [Operação](http://localhost:4201/admin/operacao). A visão cobre esta instância da API e os eventos recebidos dos navegadores. Consulte o [guia de operação](../operacao.md).

- [x] Criar a página “Operação” com período, aplicação, ambiente, versão e última coleta. Mostrar aluno, professor, API e cobrança separadamente. Dado ausente deve aparecer como “sem telemetria”.
- [x] Capturar falhas de carregamento, erros de JavaScript, falhas de navegação e latência percebida nos dois frontends. Associar um identificador de requisição aos logs do backend. Excluir campos de formulário, dados de pagamento, tokens e conteúdo das provas.
- [x] Medir as ações acadêmicas instrumentadas com identificadores de operação e requisição. Separar cancelamentos observados, rejeições e falhas técnicas.
- [x] Disponibilizar verificações da API, do login e da consulta de turmas e regras de alerta no Prometheus.
- [ ] Integrar eventos financeiros e o alerta de pagamento sem acesso após B3.
- [ ] Ativar as contas isoladas no ambiente de uso e definir o canal de notificação da equipe. Não publicar provas reais nem criar cobranças nas verificações. Permitir acesso ao diagnóstico no Grafana sem expor a credencial de métricas.

| Área | O que acompanhar | Primeira ação diante de falha |
|---|---|---|
| Professor | Login, rascunho salvo, processamento de arquivo, publicação e abertura de relatório | Filtrar versão e formato, conferir armazenamento e erro da API |
| Aluno | Início, salvamento confirmado, retomada, envio e resultado liberado | Separar falha de rede de prazo vencido. Conferir tentativa e tarefa automática |
| Backend | Disponibilidade, p95, erros por rota, fila e última execução das tarefas | Verificar versão implantada, banco, armazenamento e execução agendada |
| Financeiro | Eventos pendentes, faturas divergentes e pagamento sem acesso | Consultar o provedor e reprocessar o evento existente sem cobrar de novo |

**Critério inicial sugerido.** Alertar quando duas verificações consecutivas falharem ou um pagamento confirmado ficar sem acesso por mais de cinco minutos. Ajustar com a linha de base do piloto. Falta de amostra gera aviso de coleta, sem indicador verde artificial.

## D2 · Contas e suporte

**Entrega administrativa de 20/12/2026.** Acesse [Contas e suporte](http://localhost:4201/admin/contas) como ADMIN. Consulte o [guia de atendimento](../suporte.md). A situação administrativa independe do estado da assinatura.

- [x] Buscar por ID de conta, matrícula ou e-mail completo com dados minimizados. Filtrar por perfil e situação da conta.
- [x] Mostrar perfil, vínculo, restrição administrativa, motivo, próxima ação e histórico de suporte.
- [x] Permitir revogar sessões, reenviar convite, iniciar recuperação, bloquear ou desbloquear com justificativa. Usar convite de uso único para professores. Proteger os vínculos antes de desativar um perfil.
- [x] Exigir ADMIN na API e registrar motivo, valores anterior e posterior, alvo, autor, horário e identificador de correlação nas ações confirmadas da ficha.
- [ ] Separar permissões de suporte, financeiro, editorial e operação quando houver delegação além de ADMIN.
- [ ] Integrar filtros e ficha com plano, assinatura, fatura, cortesias, regularização e direitos efetivos após B0–B3. Exigir dupla aprovação para alterações financeiras em massa.

**Aceite.** O atendente explica um caso de “paguei e não liberou” sem pedir a senha, sem criar outra cobrança e sem precisar editar o banco.

## D3 · Gestão financeira

- [ ] Catálogo versionado de planos por público. Publicar preço, ciclo, limites e vigência apenas para novas adesões ou mudanças explicitamente aceitas.
- [ ] Filas de aguardando pagamento, em tolerância, suspensas, regularizadas, canceladas, estornos e divergências. Separar gratuita permanente de cortesia com prazo.
- [ ] Na ficha, abrir a cobrança existente, reenviar link, consultar status, reconciliar, conceder ou revogar cortesia e agendar cancelamento. Nenhum botão de suporte deve fabricar uma confirmação financeira.
- [ ] Tela de eventos com origem, data do provedor, recebimento, tentativas, resultado e reprocessamento idempotente. Ocultar credenciais e dados financeiros sensíveis.
- [ ] Verificar que tarefas de encerramento e envio automático continuam operantes durante inadimplência.

## D4 · Indicadores e incidentes

| Indicador por público | Definição operacional |
|---|---|
| Conversão | Contas da coorte gratuita com primeiro período pago confirmado dividido pelas contas elegíveis da mesma coorte |
| Receita recorrente mensal | Valor mensal equivalente das assinaturas pagas vigentes, com anual dividido por 12. Mostrar caixa recebido separadamente |
| Inadimplência | Valor vencido ainda em aberto dividido pelo valor vencido no mesmo conjunto de faturas, em data de corte explícita |
| Recuperação | Faturas vencidas regularizadas na janela divididas pelas vencidas daquela coorte |
| Cancelamento | Assinantes pagos que perderam a vigência no período divididos pelos ativos pagos no início. Separar cancelamento voluntário de atraso |
| Liberação | Tempo entre confirmação financeira e ativação efetiva, com mediana, p95 e contagem acima da meta |

- [ ] Preparar procedimentos para indisponibilidade do provedor, cobrança dupla, pagamento sem acesso e falha em massa de salvamento. Permitir pausar novas vendas e suspensões de forma independente.
- [ ] Manter registro de incidente, pessoas afetadas, ação tomada, recuperação e verificação posterior. Excluir contas internas, testes e gratuidades das métricas de receita.

## D5 · Governança e escala

- [ ] Revisar permissões periodicamente, exigir autenticação adicional para ações sensíveis e testar restauração de backups.
- [ ] Definir retenção de logs, eventos e dados financeiros. Revisar acessos de suporte e exportações. Criar trilha de consultas sensíveis além dos registros de escrita já existentes.
- [ ] Comparar disponibilidade, ativação e falhas por versão de cada aplicação. Usar os dados para decidir se o console precisa de implantação independente.
