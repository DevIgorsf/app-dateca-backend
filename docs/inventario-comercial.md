# Inventário comercial · B0

Mostra quem são os titulares, quais contas precisam de revisão e quanto cada perfil usa hoje. Serve para decidir a transição, as cotas e os preços de [Planos e cobrança](roadmap/cobranca.md). Não cria plano, cobrança ou restrição.

## Executar

Use uma conta administrativa do banco, depois da V25. A transação é somente leitura e o resultado traz totais, sem nomes, contatos ou matrículas.

~~~bash
docker compose exec -T db sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -t -u"$MYSQL_USER" "$MYSQL_DATABASE"' < scripts/inventario_contas.sql
~~~

| Relatório | Como ler |
|---|---|
| 1. Destino | Cada conta aparece em uma única linha. `REVISAR_SEM_COBRANCA` traz o motivo |
| 2. Conferência | Contas e perfis contados direto nas tabelas. A soma de contas por papel deve ser igual à do relatório 1 |
| 3. Uso | Total histórico e dos últimos 30 dias. Mediana, p90 e máximo consideram só as contas ativas naquela operação |
| 4. Sem titular | Registros cujo dono não tem conta. Ficam fora do relatório 3. Em `question`, são questões sem autor vinculado |

O banco não registra a data de cadastro da conta, a data de criação das questões avulsas nem as páginas processadas por arquivo. Esses números não aparecem no inventário. O custo por página precisa ser medido antes de definir a cota de importação.

## Exceções

Obtenha os IDs com [auditar_vinculos.sql](../scripts/auditar_vinculos.sql) e siga a [conferência de identidade](identidade-academica.md). Enquanto o motivo existir, a conta mantém o acesso atual e não pode ser cobrada.

| Motivo | Tratamento |
|---|---|
| PAPEL_AUSENTE, LOGIN_AUSENTE | Confirmar o titular. Se ninguém usa a conta, tratar pelo suporte |
| LOGIN_DUPLICADO, MATRICULA_DUPLICADA | Descobrir qual registro pertence ao titular. Não escolher o primeiro |
| PAPEL_DIVERGENTE | Conferir o papel. Um administrador com perfil acadêmico precisa de decisão antes de entrar no catálogo |
| CONTA_SEM_PERFIL | Vincular ao perfil correto depois de confirmar a identidade |
| MATRICULA_DIVERGENTE | Conferir a mudança de matrícula. O vínculo atual continua valendo |

## Transição aprovada

Aprovada em 21/12/2026 e aplicada pela migração V32 na M4 ([Acessos e planos](acessos-api.md)). Os itens 3 e 5 continuam pendentes: a conta em revisão ainda não é marcada, porque não há contratação.

1. Toda conta regular de aluno ou professor entra no plano gratuito do seu perfil. ADMIN fica fora do catálogo.
2. As contas existentes na data da B1 recebem uma concessão "legado", que preserva o que já usam, sem cobrança e sem data de fim. Encerrar a concessão exige decisão e aviso prévio.
3. Contas em revisão recebem a mesma concessão e ficam impedidas de contratar até a correção.
4. Provas atribuídas, resultados e dados anteriores continuam disponíveis em qualquer plano.
5. As cotas do gratuito só são definidas depois de executar o relatório 3 no ambiente de uso. A medição do ambiente de desenvolvimento não representa os usuários.

## Concluir a etapa

- [x] Consulta de contas, exceções e uso, com teste automático dos totais.
- [ ] Executar no ambiente de uso e guardar o resultado com acesso restrito.
- [ ] Dar destino a cada exceção encontrada.
- [x] Aprovar a transição.
