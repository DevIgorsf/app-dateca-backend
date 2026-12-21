# Identidade acadêmica e permissões · C1

## Implantação

1. Confirmar o backup e a versão V20 antes de atualizar uma instalação existente. Usar Flyway com DATECA_FLYWAY_ENABLED=true e DATECA_DDL_AUTO=validate, como no Compose do projeto. A criação automática de colunas pelo Hibernate não preenche vínculos de dados legados.
2. Evitar gravações de cadastros pela versão antiga durante a atualização. A V21 cria a chave de usuário em student e professors e preenche as correspondências inequívocas por login, papel e matrícula. Nenhum vínculo é inferido de nome ou e-mail.
3. Executar [auditoria de vínculos](../scripts/auditar_vinculos.sql) com uma conta administrativa do banco. O resultado usa IDs e motivos. Não distribuir o relatório a perfis acadêmicos.
4. Conferir manualmente os casos sem vínculo, registros duplicados e mudanças de matrícula. Confirmar a identidade do titular antes de associar uma conta existente. Não escolher o primeiro registro e não recriar a conta para resolver uma divergência.
5. Em rollback do backend, preservar as colunas. Verificar novamente a auditoria antes de retomar a nova versão, pois cadastros feitos pela versão anterior não preenchem os vínculos.

## Regras

- O cadastro de professores e alunos vincula a conta ao perfil na mesma transação. Uma mudança de matrícula não muda o login automaticamente nem transfere o vínculo para outro perfil. Login e matrícula divergentes aparecem na auditoria.
- A edição de uma questão avulsa exige o usuário autor ou administrador. Questões sem autor vinculado ficam sob gestão administrativa. Só o autor e a administração consultam uma questão própria. O banco oficial é compartilhado.
- Os diretórios globais e seus totais são administrativos. Professores consultam o próprio perfil, as provas autorizadas, matérias, questões e ranking resumido. A aplicação não oferece um diretório de turma antes de existirem matrículas de turma.
- O ranking expõe nome, pontos e posição. Listas de matérias oferecem apenas a identificação e o nome do docente associado.
- Os links do cliente para importação redirecionam professores e administradores ao painel. A URL de destino vem de painelUrl na configuração Angular. Conferir o domínio em cada ambiente antes de publicar. O redirecionamento não envia tokens e pode exigir novo login. O destino permitido é a lista de importações ou a revisão de um rascunho identificado por UUID. O professor encontra ali um aviso com a situação dos rascunhos que deixou, porque só a administração importa provas.
- Turmas, assinatura, inadimplência e cortesias não fazem parte desta alteração. Não usar o papel da conta para inferir pagamento.

## Validação

Conferir que os diretórios respondem 403 para professores e alunos, que o painel docente não solicita os totais administrativos e que um professor não consegue alterar a questão avulsa de outro. Ao abrir o link antigo de revisão em outro navegador, autenticar com o mesmo titular e conferir o rascunho. Uma segunda conta não deve obter conteúdo do primeiro titular.
