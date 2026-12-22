# Planos, cobrança e recuperação de acesso

[Mapa geral](README.md) · [Operação administrativa](administracao.md)

**Decisão confirmada.** Alunos, professores e instituições terão planos independentes, contratados por segmento do banco de questões. O [MVP](mvp.md) define os usuários, as regras do banco e a ordem das entregas. Este documento especifica o modelo de acesso e a cobrança futura. Os nomes comerciais, limites, prazos, preços e provedor ainda devem ser aprovados.

## 1. Catálogo proposto

Os benefícios de cada oferta estão em revisão, inclusive os do plano gratuito, e devem ser editáveis no painel. Começar com um ciclo mensal. Uma cortesia é uma concessão temporária de benefícios, não uma venda. ADMIN é uma função operacional fora do catálogo. Manter uma política de transição para os usuários atuais antes de restringir qualquer recurso que já utilizam.

| Recurso | Aluno | Professor | Instituição |
|---|---|---|---|
| Banco oficial | Do segmento contratado, conforme o plano | Do segmento contratado, conforme o plano | Dos segmentos do contrato, para as vagas ocupadas |
| Estudo | Simulado, quiz, caderno e evolução | — | Relatórios das turmas, sem o estudo pessoal do aluno |
| Provas | Entre colegas e desafios | Montagem para turmas e relatórios | As aplicadas nas turmas dela |
| Questões próprias | Nas próprias provas | Nas próprias provas | — |
| Importação | Não | Não | Não |
| Pessoas | — | Turmas próprias | Vagas de professor e de aluno, geridas pelos gestores |
| Acesso à conta, suporte e dados anteriores | Sim | Sim | Sim |

Não anunciar um recurso em desenvolvimento como benefício disponível. O plano de um professor não transfere benefícios comerciais aos alunos e vice-versa. O plano institucional beneficia só quem ocupa uma vaga aceita. Quem também tem plano próprio usa o melhor dos dois. Uma conta paga não adquire permissão de ADMIN.

**Como definir preços e limites.** Medir uso por perfil, custo de processamento e armazenamento, suporte, taxa de pagamento e conversão. Separar custo por prova publicada de custo por página processada. Simular limites sobre a distribuição real de uso e levantar quantos usuários atuais seriam afetados. Validar disposição a pagar em um piloto com oferta explícita. Definir valor em centavos e moeda, periodicidade, condições de renovação, cancelamento e política de mudança de preço. Não cobrar automaticamente a base legada.

## 2. Modelo de acesso

Avaliar quatro dimensões separadamente em cada operação protegida.

1. **Identidade e conta.** A conta existe e está ativa, bloqueada administrativamente ou encerrada? Bloqueio de segurança impede acesso comum e prevalece sobre pagamento ou cortesia. Permitir um canal externo de suporte. O usuário bloqueado não deve ficar impossibilitado de solicitar o cancelamento.
2. **Papel e objeto.** O papel e a titularidade permitem atuar sobre aquele recurso? Exemplos incluem aluno destinatário, professor responsável e operador autorizado.
3. **Direitos comerciais.** Para o público correspondente, unir a base gratuita, benefícios pagos vigentes, tolerância válida e concessões autorizadas. Uma fatura em aberto não equivale a bloqueio administrativo.
4. **Contexto e cota.** Verificar período, saldo e regras da operação. Uma tentativa já iniciada e uma prova já distribuída têm proteção de continuidade. Não permitir criar uma segunda tentativa usando essa exceção.

**Resultado sugerido.** Retornar decisão, código de motivo, recurso, limite, consumo, vigência, instante de reavaliação e ação possível. Validar no servidor mesmo com acesso direto à API. A interface usa o resultado para orientar o usuário. Renovar o estado ao abrir a aplicação, voltar do pagamento, receber mudança de direito ou chegar ao próximo prazo.

## 3. Ciclo de vida e regras de negócio

A **suspensão financeira** inativa os benefícios pagos. A proposta é manter conta gratuita e área de regularização, preservando material e resultados. Se o negócio exigir acesso mínimo em vez do gratuito, definir essa política explicitamente por oferta, mantendo login, pagamento, cancelamento, suporte, histórico e continuidade acadêmica.

| Situação | Acesso e próximo passo |
|---|---|
| Cadastro gratuito | Liberar pacote do perfil sem criar cliente externo, fatura ou data de vencimento. Não entra na rotina de atraso. |
| Primeira contratação pendente | Continuar gratuito até confirmação válida. Reutilizar checkout ou cobrança pendente. Expiração da primeira cobrança não gera suspensão de uma conta gratuita. |
| Primeiro pagamento confirmado | Conciliar titular, assinatura, fatura, período, valor e moeda. Registrar pagamento e habilitar benefícios do período uma única vez. |
| Renovação paga antecipadamente | Registrar o período futuro, sem reduzir o já pago nem somar dias em duplicidade. |
| Falha ou vencimento de renovação | Respeitar o período pago até o fim. Depois, aplicar tolerância configurada, sugerida inicialmente em três dias corridos. Avisar o titular e oferecer a mesma fatura. |
| Tolerância encerrada | Reconsultar a fatura antes de suspender. Se o provedor estiver indisponível ou os dados forem inconclusivos, manter o último acesso conhecido e abrir divergência. |
| Suspensão por atraso | Retirar os benefícios pagos. Preservar dados e operações protegidas. Mostrar motivo e caminho para regularização. Definir limite de novas cobranças para evitar acúmulo de dívida. |
| Pagamento após suspensão | Recalcular cobertura. Se o pagamento quitar o período aplicável e não houver bloqueio independente, restaurar automaticamente. Se cobrir apenas período antigo, registrar quitação e mostrar a pendência correta. |
| Cancelamento voluntário | Interromper a renovação no provedor e confirmar a data efetiva. Preservar acesso até o fim do período pago. Após isso, voltar ao gratuito, sem tratar cancelamento como atraso. |
| Estorno integral, parcial ou contestação | Registrar evento e reconciliar o saldo do período. Encaminhar divergências para análise. Não apagar conta nem retirar automaticamente outro período pago. |
| Cortesia | Conceder recursos com motivo, operador, início e fim. Ao expirar, recalcular assinatura e plano gratuito. Não marcar fatura como paga. Uma cortesia não cancela uma renovação existente. |
| Pagamento durante bloqueio administrativo | Registrar a cobertura financeira. Manter o bloqueio, sinalizar ao suporte e reavaliar somente após desbloqueio autorizado. |

**Exemplo verificável.** Um professor tem cobertura até 10/05 às 23h59 no horário de Brasília. Sem renovação, a tolerância proposta cobre os dias 11 a 13. Na virada para 14/05, o servidor confirma a pendência e suspende os benefícios pagos. Uma prova já aberta continua disponível aos alunos. Às 10h, a renovação do período vigente é confirmada. A próxima consulta libera o professor automaticamente. Um aviso antigo de vencimento recebido às 10h05 não volta a suspendê-lo.

Armazenar instantes em UTC e definir fuso e datas de competência no contrato. Usar intervalos com fim exclusivo e um relógio injetável. Não inferir um mês como 30 dias fixos. Testar fevereiro e vencimentos nos dias 29, 30 e 31.

## 4. Persistência proposta

| Registro | Dados e restrições principais |
|---|---|
| Conta comercial | ID interno, público e titular, que é uma pessoa (usuarios.id) ou uma instituição. Unicidade por titular e público. Usar ID estável, nunca matrícula ou e-mail como chave financeira. |
| Plano e versão | Público, código, versão, preço, moeda, intervalo, vigência e disponibilidade para novas vendas. Versão contratada imutável. |
| Benefício do plano | Código de recurso, habilitação, limite, unidade e janela. Distinguir sem limite, bloqueado e quantidade zero. |
| Cliente do provedor | Conta, provedor, ambiente e referência externa única. Nunca misturar produção e homologação. |
| Assinatura | Conta, versão, identificação externa, situação, renovação, cobertura, tolerância e cancelamento agendado. Uma contratação corrente por conta e público, protegida contra concorrência. |
| Fatura e pagamentos | Competência, valor devido, moeda, vencimento, valor confirmado, tentativas, devoluções e IDs externos únicos. Uma fatura pode ter várias tentativas. |
| Evento recebido | Provedor, ambiente e ID de evento únicos, tipo, referência, datas, estado, tentativas e erro sanitizado. Registrar também a operação de negócio para deduplicar eventos diferentes da mesma liquidação. |
| Concessão e restrição | Conta, tipo, recurso, motivo, vigência, autor e revogação. Separar segurança de benefício comercial. |
| Consumo | Conta, recurso, janela, operação única, reserva, confirmação ou devolução. Reservar atomicamente antes de trabalho oneroso e devolver em falha. |
| Auditoria e mensagens pendentes | Alteração, estado anterior e posterior, causa, autor e correlação. Gravar notificação pendente na mesma transação e enviar depois, com deduplicação. |

O modelo atual tem um papel por usuário. Ofertas independentes não exigem migrar para múltiplos papéis agora. Se a mesma pessoa precisar atuar como aluno e professor no mesmo login, planejar identidade com vínculos explícitos e seleção de contexto antes de unificar os perfis. Não combinar contas por coincidência de e-mail.

## 5. Serviços e contratos propostos

| Componente | Responsabilidade |
|---|---|
| Catálogo | Publicar versões, consultar ofertas por público e validar contratação pelo valor armazenado no servidor. |
| Assinaturas | Iniciar checkout, alterar renovação e registrar cobertura. Para o piloto, mudança de modalidade paga entra no próximo ciclo, evitando rateio implícito. |
| Adaptador de pagamentos | Criar ou consultar cliente, checkout, assinatura e fatura. Cancelar renovação, validar notificações e traduzir estados externos. |
| Conciliação | Consumir eventos persistidos, conferir estado externo e recuperar notificações perdidas. Processar apenas uma vez o efeito de cada pagamento. |
| Acesso e uso | Resolver direitos atuais, registrar motivo de negativa e proteger cotas concorrentes. |
| Operação | Consultar divergências, revisar decisões, conceder cortesia e revogar sessões administrativas. |
| Comunicação | Avisar vencimento, atraso, suspensão, reativação, mudança de plano e cancelamento. Uma mensagem por mudança efetiva e canal. |

### API mínima

| Contrato proposto | Uso |
|---|---|
| GET /planos | Catálogo elegível para o público. Sem dados de outros usuários. |
| GET /me/acessos | Benefícios, limites, consumo, motivo das restrições e próxima avaliação. |
| GET /me/assinatura e GET /me/faturas | Resumo e histórico paginado do titular autenticado. |
| POST /me/assinatura/checkout | Receber versão da oferta e chave de idempotência. Retornar checkout seguro ou operação pendente existente. |
| POST /me/faturas/{id}/regularizar | Verificar titularidade, atualizar situação e permitir pagamento da fatura pertinente. |
| POST /me/assinatura/cancelamento | Registrar pedido idempotente e retornar a data efetiva confirmada ou estado de processamento. |
| POST /integracoes/pagamentos/{provedor}/eventos | Endpoint restrito à autenticação do provedor, independente do JWT de usuário. Persistir antes de confirmar recebimento. |
| GET /operacao/contas e GET /operacao/contas/{id} | Filtros e diagnóstico por permissão, sem expor dados de cartão ou credenciais. |
| POST /operacao/contas/{id}/concessoes e POST /operacao/contas/{id}/restricoes | Motivo obrigatório, vigência e auditoria. Revogação explícita e rastreada. |
| POST /operacao/faturas/{id}/conciliar | Consultar a origem e reprocessar. Não criar cobrança nem aceitar “pago” enviado pelo operador. |

**Erros.** Reservar 401 para autenticação inválida, 403 para falta de direito com código de motivo e 409 para conflito de operação. Adaptar os interceptadores dos dois Angular para não encerrar a sessão por limite comercial. Não revelar informações financeiras ao negar acesso a recurso de terceiro.

## 6. Confirmação, segurança e conciliação

1. Criar operação interna e chave única antes de chamar o provedor. Em timeout, procurar a operação antes de repetir. Preço, público e titular vêm do backend. Preferir checkout hospedado, sem armazenar cartão ou código de segurança.
2. Tratar a página de retorno como informativa. Ela consulta a situação atual e mostra “aguardando confirmação” quando necessário. Uma URL de sucesso não libera acesso.
3. Validar a autenticidade de cada evento conforme o provedor, conferir ambiente, limitar tamanho e gravar de forma durável. Confirmar rapidamente o recebimento. Se a gravação falhar, permitir nova entrega.
4. Processar em segundo plano, com exclusão concorrente por assinatura. Consultar o provedor em caso de conflito ou ordem incerta. Não substituir um estado liquidado por evento de atraso antigo.
5. Em uma transação, atualizar fatura, cobertura e direitos e registrar a mensagem pendente. Invalidar cache e atualizar as duas aplicações. Novas requisições devem perceber a alteração mesmo com JWT antigo.
6. Reprocessar falhas transitórias com intervalo crescente. Encaminhar eventos não associados, moeda ou valor divergentes e falhas repetidas para uma fila administrativa. Não associar apenas por e-mail.
7. Conciliar frequentemente pendências recentes, verificar novamente antes de suspensão e realizar varredura diária por período. Para o piloto, propor verificação a cada 15 minutos das pendências e meta de liberação em até cinco minutos após confirmação recebida. Medir também a demora até receber o evento.
8. Manter chaves separadas por ambiente, rotacionáveis, fora do código. Evitar dados de pagamento em logs, métricas e alertas. Definir retenção, acesso e descarte antes da produção.

### Provedor a avaliar

Para uma operação em reais com demanda por Pix, boleto e cartão, testar primeiro o Asaas em homologação. Verificar quais meios renovam automaticamente e quais exigem uma ação em cada competência. A documentação distingue [assinaturas](https://docs.asaas.com/docs/assinaturas) de [Pix Automático](https://docs.asaas.com/docs/diferen%C3%A7a-entre-pix-autom%C3%A1tico-e-assinaturas-1). Os [eventos de cobrança](https://docs.asaas.com/docs/webhook-para-cobrancas) distinguem confirmação de recebimento de saldo. Definir o evento elegível por método e evitar ativar duas vezes. Seguir a [orientação de idempotência](https://docs.asaas.com/docs/como-implementar-idempotencia-em-webhooks).

Comparar com [Stripe Billing](https://docs.stripe.com/billing/subscriptions/webhooks) usando os mesmos casos de contratação, falha, renovação, cancelamento e reembolso. Comparar disponibilidade para a conta real, custo total por meio, repasse, recuperação de falhas, portal, suporte e exportação. Selecionar um único provedor para o piloto. Nenhum provedor está contratado ou integrado por este plano.

## 7. Sequência de implementação

| Etapa | Entrega | Verificação antes da próxima |
|---|---|---|
| B0 · Inventário | Listar contas, papéis e vínculos. Separar órfãos, duplicidades e exceções. Medir uso atual e definir oferta de transição. | Totais reconciliados por perfil, sem chamadas de cobrança. [Consulta disponível e transição aprovada](../inventario-comercial.md). Falta executar no ambiente de uso. |
| B1 · Base local | Migrações aditivas na próxima versão livre do Flyway, catálogo por perfil, conta comercial, concessões e auditoria. Cadastro novo nasce gratuito. | Executar migração duas vezes sem duplicar contas. Legado mantém os direitos acordados. Implementada na M4 (V32), com teste da repetição. |
| B2 · Acesso simulado | Serviço central, consulta de direitos, painel administrativo e comparação entre política atual e futura sem negar ações. | Conferir negativas simuladas, titularidade e cotas em paralelo. Desligar a política sem alterar dados acadêmicos. Implementada na M4 em observação: nada é negado. |
| B3 · Homologação | Adaptador, checkout, eventos autenticados, pagamento, renovação e cancelamento. | Percorrer os dois públicos sem débito real. Uma operação por contratação e um benefício por período. |
| B4 · Recuperação | Rotinas de tolerância, suspensão, reativação, avisos, conciliação e fila de exceções. | Simular tempo, atraso de evento, queda do provedor e pagamento posterior. |
| B5 · Interfaces | Minha assinatura nos dois aplicativos, central operacional, métricas, suporte e procedimentos de incidentes. | Teste integral com conta gratuita, pagante, suspensa, cortesia e bloqueio administrativo. |
| B6 · Piloto | Adesão voluntária, primeiro com pequeno grupo de um público e depois do outro. Ativação independente por público. | Acompanhar ao menos um ciclo de renovação e confrontar acesso com extrato do provedor antes de ampliar. |

**Reversão.** Pausar novas vendas e suspensões por chaves independentes. Continuar recebendo eventos, atendendo cancelamentos e conciliando pagamentos. Restaurar os últimos direitos válidos, registrar divergências e corrigir os efeitos financeiros no provedor quando necessário. Desativar uma tela não interrompe uma cobrança recorrente.

## 8. Testes obrigatórios para o piloto proposto

Executar os cenários para aluno e professor, com relógio controlado, duas instâncias da API e contas de teste distintas.

- [ ] Conta gratuita nunca cria fatura nem é suspensa pelo processo de vencimento.
- [ ] Conta existente conserva histórico e benefícios de transição. Uma matrícula ambígua fica em revisão sem cobrança.
- [ ] Contratação de oferta do outro perfil é rejeitada. Alterar valor no navegador não muda o preço contratado.
- [ ] Duplo clique, dois dispositivos e timeout de checkout resultam em uma única contratação.
- [ ] Evento inválido, valor incorreto, ambiente trocado e titular desconhecido não concedem acesso.
- [ ] Evento repetido, confirmação seguida de recebimento e atraso fora de ordem geram uma única cobertura.
- [ ] Renovação vencida entra em tolerância. Pagamento durante o prazo evita suspensão. Pagamento posterior restaura acesso sem novo login.
- [ ] Quitação de competência antiga não dá cobertura futura. Cancelamento programado respeita o período pago.
- [ ] Falha do provedor não suspende usuários em massa. Conciliação restaura evento perdido.
- [ ] Estorno parcial, contestação, bloqueio administrativo e cortesia com prazo são tratados separadamente.
- [ ] Professor suspenso não perde provas aplicadas. Aluno gratuito conclui a atividade. Vencimento durante tentativa não perde resposta ou resultado.
- [ ] Duas operações simultâneas disputando a última unidade disponível não ultrapassam o limite.
- [ ] Usuário não acessa fatura de terceiro. Consulta administrativa sensível e mudança de direito deixam registro.
- [ ] Pausa do piloto mantém suporte, cancelamento, recebimento de eventos e direitos já pagos.

## 9. Decisões pendentes antes de vender

1. Definir recursos gratuitos permanentes. A [regra de transição](../inventario-comercial.md) para a base atual foi aprovada em 21/12/2026.
2. Aprovar preços, cotas, periodicidades e política de tolerância por público.
3. Confirmar se o professor continuará entrando por convite ou se poderá se cadastrar diretamente.
4. Escolher o provedor e validar meios recorrentes, cancelamentos, contestações, suporte e conciliação em homologação.
5. Validar com responsáveis fiscal e jurídico o fluxo de faturamento, termos, cancelamentos, comunicações, tratamento de dados e eventuais contas de menores.
6. Nomear responsáveis pela operação, autorizar o piloto e definir critérios de pausa e retomada.
