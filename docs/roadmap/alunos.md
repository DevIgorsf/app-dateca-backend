# Alunos | Estudo, prova e recuperação de aprendizagem

[Mapa geral](README.md) · [Fluxos compartilhados](compartilhado.md) · [Cobrança](cobranca.md)

**Objetivo.** Ao entrar, o aluno consegue escolher a próxima ação, concluir uma avaliação com segurança e transformar erros em um plano de estudo.

## Diagnóstico

| Jornada | Já existe | Próxima decisão |
|---|---|---|
| Descoberta | Dashboard, quiz, minhas provas, catálogo disponível, criação manual, amizades e ranking | Separar tarefas atribuídas, estudo livre e autoria pessoal. A avaliação obrigatória vem antes da competição. |
| Prática | Simulado com o banco oficial inteiro, filtrado por área, especialidade, assunto, banca, ano, não respondidas e erradas. O código limita a 100 questões e 300 minutos. | Aproveitar o simulador para sugerir sessões a partir de lacunas reais. Não confundir teto técnico com limite comercial. |
| Avaliação | Tentativa, respostas salvas, temporizador, envio automático e correção adiada | Mostrar quando o servidor confirmou a última resposta e como retomar após desconexão. |
| Retenção | Caderno com quatro caixas, revisões em 1, 3, 7 e 15 dias, sequência, metas, conquistas e notificações | Concentrar atividades vencidas e futuras em uma fila diária. Evitar recomendar questões cujo gabarito não foi liberado. |
| Correção | Comentários, referências, envio de relatos e histórico de correções com nota anterior e nova | Exibir também os relatos ainda sem decisão. |

## A1 · Página Hoje

- [ ] Ordenar cartões por tentativa em andamento, prazo mais próximo, revisões vencidas e estudo livre. Exibir horário local, duração, situação da entrega e previsão de liberação.
- [ ] Distinguir “Minhas criações”, “Recebidas”, “Disponíveis” e “Concluídas”. Integrar à visão geral as provas que já aparecem em **Minhas turmas**.
- [ ] Sugerir a primeira atividade para contas novas. Oferecer revisão curta para quem já acumulou erros. Manter o ranking como opção secundária.
- [ ] Separar falha de carregamento, lista vazia, prazo encerrado, falta de autorização e limite de plano. Cada estado deve oferecer uma ação útil.

**Aceite.** Uma conta sem histórico inicia uma prática. Outra com prova iniciada retoma a mesma tentativa. Uma terceira com nota retida vê a data sem receber pistas do gabarito.

## A2 · Fazer prova com segurança

- [ ] Navegador de questões com respondidas, em branco e marcadas para conferir. Eliminação visual de alternativas e ampliação de figuras com teclado e toque.
- [ ] Exibir salvamento em andamento, salvo no servidor, falha e nova tentativa. Manter o prazo do servidor como referência e impedir que uma aba antiga sobrescreva resposta mais recente.
- [ ] Conferência final com faltantes, tempo e confirmação de entrega. Se a rede cair no encerramento, mostrar o resultado do envio automático ao reconectar.
- [ ] Testar leitores de tela, ordem de foco, contraste, zoom e telas pequenas. Explicar a correção por texto além da cor.

**Aceite.** Interromper a conexão, retomar e entregar produz uma submissão. O histórico mostra o que foi recebido. O vencimento comercial no meio da prova não interrompe a tentativa.

## A3 · Assinatura e regularização

- [ ] Mostrar “Meu plano” com modalidade gratuita, consumo, opções de mudança, período pago e histórico de cobranças. Diferenciar atraso de pagamento em processamento.
- [ ] Permitir regularizar a fatura existente, cancelar a renovação e voltar ao gratuito. Manter histórico e acesso às avaliações atribuídas.
- [ ] Oferecer contratação de forma contextual no estudo avançado. Não interromper uma prova para oferecer assinatura.

**Aceite.** Aluno gratuito responde à prova do professor. Aluno com pagamento pendente não recebe cobrança duplicada ao voltar do checkout. Pagamento reconhecido atualiza os benefícios sem novo cadastro.

## A4 · Feedback e estudo dirigido

- [ ] Unir resultado, referência e ação “Revisar este tópico”. Permitir repetir erros em uma sessão de prática separada da nota oficial.
- [ ] Mostrar quantidade de respostas e janela da análise, distinguindo erro, omissão e revisão. Não classificar como fraqueza um tópico com amostra insuficiente.
- [x] Avisar sobre decisões publicadas e explicar a mudança de nota.
- [ ] Acompanhar relatos abertos e em análise.
- [ ] Comparar sessões equivalentes e medir quantos erros voltaram a ocorrer após revisão.

**Indicadores.** Tempo até a primeira resposta, taxa de retomada, entregas confirmadas, revisões realizadas no prazo e reincidência de erros por tópico. Medir separadamente alunos convidados e usuários de estudo livre.

**Referências internas.** [Caderno](../caderno-api.md), [progresso](../progresso-api.md), [tempo de prova](../prova-tempo-e-simulado-api.md) e [notificações](../notificacoes-api.md).
