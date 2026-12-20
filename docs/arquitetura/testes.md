# AR1 · Testes de arquitetura do backend

[Arquitetura](README.md) · [Roadmap](../roadmap/arquitetura.md) · [Teste](../../src/test/java/com/dat/dateca/arquitetura/ArquiteturaTest.java) · [Inventário](../../src/test/resources/arquitetura/legado.tsv)

## Executar e interpretar

Com o Java 25 na raiz do backend, execute o teste isolado sem subir o Spring ou o MySQL.

~~~sh
sh mvnw -B -Dtest=ArquiteturaTest test
~~~

O [CI da API](../../.github/workflows/ci.yml) já executa a fase Maven `verify`, que inclui o teste pelo nome. O ArchUnit 1.5.1 é uma dependência de teste. A análise lê as classes compiladas junto a DatecaApplication, incluindo referências escritas sem import. Detecta ausência dos pacotes monitorados e grava as dependências observadas em `target/arquitetura-atual.tsv`. Após mover ou remover classes, execute `sh mvnw -B clean -Dtest=ArquiteturaTest test` para descartar bytecode residual.

Uma ocorrência é a combinação de regra, classe de origem e tipo de destino. Usar o mesmo tipo em outro método da mesma classe não cria uma segunda ocorrência. Uma referência pode infringir mais de uma regra. As contagens abaixo registram a fotografia inicial de 20/12/2026, com 554 ocorrências em 95 classes de origem.

| Regra | O que impede em código novo | Ocorrências iniciais |
|---|---|---:|
| DOM_BANCO | Dependências de JDBC, ORM ou Spring Data no domínio | 383 |
| DOM_SPRING | Outras dependências Spring no domínio | 118 |
| DOM_CAMADA | Domínio acessando aplicação, transporte ou infraestrutura internos | 7 |
| APP_PERSISTENCIA | Aplicação importando infraestrutura, tipos de persistência ou repositórios Spring Data | 13 |
| API_BANCO | API ou controller dependendo de persistência, incluindo tipos de paginação Spring Data | 13 |
| EXAM_IMPORTACAO | Novas referências diretas entre exam e importacao fora de contracts | 20 |

Mapeamento ORM, paginação Spring Data e acesso SQL têm custos de migração diferentes. A presença de uma anotação JPA não prova que uma classe execute consultas. As portas atuais em `importacao.domain.ports` aparecem no inventário por ainda estarem fora da fronteira pública de destino. A AR2 definirá as demais fronteiras e a verificação de ciclos. A análise estática não atribui propriedade de tabelas, não interpreta SQL e não detecta dependências estabelecidas apenas em tempo de execução.

## Tratar uma falha

1. **Dependência nova.** Leia regra, origem e destino. Retire a dependência ou mova a integração para uma porta e um adaptador. Exemplo em suporte, delegar a consulta a um caso de uso em vez de injetar JdbcTemplate no controller.
2. **Exceção obsoleta.** Remova só a linha correspondente no inventário e repita o teste. Uma mudança de nome aparece como uma retirada e uma inclusão. Confira a equivalência antes de migrar o registro.
3. **Exceção necessária.** Submeta a alteração do TSV em revisão explícita com motivo, fase de retirada e diferença em relação à regra. O teste valida o formato e impede duplicatas. A aprovação é humana. A saída em target serve para diagnóstico e nunca substitui automaticamente a lista.
4. **Pacote ausente.** Confira o diretório compilado e o escopo da migração. Se o pacote foi aposentado, atualize o mapa e o conjunto de pacotes esperados na mesma revisão.

## Prova negativa executada

Em uma cópia isolada do projeto, com o inventário inicial, foram introduzidas as mudanças abaixo. A execução retornou falha com três dependências novas e uma exceção obsoleta. As alterações de simulação ficaram fora do repositório.

| Mudança temporária | Diagnóstico esperado e observado |
|---|---|
| Campo estático de tipo Spring ApplicationContext em PrazoResposta | DOM_SPRING identificou o tipo e a classe de domínio |
| Campo JdbcTemplate com nome qualificado em EdicaoProvaService | APP_PERSISTENCIA acusou o novo destino mesmo com exceções já existentes na classe |
| ExemploController com JdbcTemplate | API_BANCO identificou o novo controller |
| Linha adicional para PrazoResposta e a anotação Spring Service sem referência real | O inventário acusou uma exceção obsoleta |

A verificação positiva usa o projeto sem esses exemplos e um banco MySQL isolado para a suíte completa.
