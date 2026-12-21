# Testes de arquitetura do backend

[Arquitetura](README.md) · [Módulos](modulos.md) · [Roadmap](../roadmap/arquitetura.md) · [Teste](../../src/test/java/com/dat/dateca/arquitetura/ArquiteturaTest.java) · [Inventário de classes](../../src/test/resources/arquitetura/legado.tsv) · [Inventário de arestas](../../src/test/resources/arquitetura/contextos.tsv)

## Executar e interpretar

Com o Java 25 na raiz do backend, execute o teste isolado sem subir o Spring ou o MySQL.

~~~sh
sh mvnw -B -Dtest=ArquiteturaTest test
~~~

O [CI da API](../../.github/workflows/ci.yml) já executa a fase Maven `verify`, que inclui o teste pelo nome. O ArchUnit 1.5.1 é uma dependência de teste. A análise lê as classes compiladas junto a DatecaApplication, incluindo referências escritas sem import. Detecta ausência dos pacotes monitorados e grava as dependências observadas em `target/arquitetura-atual.tsv`. Após mover ou remover classes, execute `sh mvnw -B clean -Dtest=ArquiteturaTest test` para descartar bytecode residual.

Uma ocorrência é a combinação de regra, classe de origem e tipo de destino. Usar o mesmo tipo em outro método da mesma classe não cria uma segunda ocorrência. Uma referência pode infringir mais de uma regra. A AR1 registrou 554 ocorrências em 95 classes de origem. A AR2 substituiu EXAM_IMPORTACAO por CONTEXTO, que cobre todos os módulos, e incluiu CONTRATOS. A AR2 registrou 830 ocorrências em 133 classes de origem. Depois da AR3, restavam 816 ocorrências em 129 classes. Depois da AR4, restavam 797 em 127 classes. Depois da AR5, restavam 664 em 107 classes. Depois da AR6, restam 470 em 79 classes, todas com fase AR10. Um tipo array conta como o tipo do seu componente, e tipos primitivos não contam como dependência.

| Regra | O que impede em código novo | Ocorrências |
|---|---|---:|
| DOM_BANCO | Dependências de JDBC, ORM ou Spring Data no domínio | 370 |
| DOM_SPRING | Outras dependências Spring no domínio | 80 |
| DOM_CAMADA | Domínio acessando aplicação, transporte ou infraestrutura internos | 0 |
| APP_PERSISTENCIA | Aplicação importando infraestrutura, tipos de persistência ou repositórios Spring Data | 3 |
| API_BANCO | API ou controller dependendo de persistência, incluindo tipos de paginação Spring Data | 7 |
| CONTEXTO | Referência a tipo de outro módulo fora do seu pacote contracts. A Plataforma é exceção como destino. | 10 |
| CONTRATOS | Tipo em contracts dependendo de algo além de Java e de outros contracts | 0 |

Mapeamento ORM, paginação Spring Data e acesso SQL têm custos de migração diferentes. A presença de uma anotação JPA não prova que uma classe execute consultas. As portas atuais em `importacao.domain.ports` aparecem no inventário por ainda estarem fora da fronteira pública de destino. A análise estática não atribui propriedade de tabelas, não interpreta SQL e não detecta dependências estabelecidas apenas em tempo de execução.

## Módulos e ciclos

O teste `contextosSemArestasNovasECicloSomenteNoLegado` aplica o [mapa de módulos](modulos.md). Ele falha em quatro casos: uma classe de `com.dat.dateca` sem módulo, uma aresta entre módulos ausente de contextos.tsv, uma aresta registrada que deixou de existir, e um ciclo formado apenas por arestas ALVO. Cada aresta tem a situação ALVO, para direção aceita, ou a fase em que deve ser retirada. O teste `detectaCicloEntreContextos` verifica a detecção de ciclos e exemplos do mapa.

## Tratar uma falha

1. **Dependência nova.** Leia regra, origem e destino. Retire a dependência ou mova a integração para uma porta e um adaptador. Exemplo em suporte, delegar a consulta a um caso de uso em vez de injetar JdbcTemplate no controller.
2. **Exceção obsoleta.** Remova só a linha correspondente no inventário e repita o teste. Uma mudança de nome aparece como uma retirada e uma inclusão. Confira a equivalência antes de migrar o registro.
3. **Exceção necessária.** Submeta a alteração do TSV em revisão explícita com motivo, fase de retirada e diferença em relação à regra. O teste valida o formato e impede duplicatas. A aprovação é humana. A saída em target serve para diagnóstico e nunca substitui automaticamente a lista.
4. **Classe sem módulo ou aresta nova.** Siga [Manter o mapa](modulos.md#manter-o-mapa). Registrar uma aresta exige revisão explícita, como no inventário de classes.
5. **Pacote ausente.** Confira o diretório compilado e o escopo da migração. Se o pacote foi aposentado, atualize o mapa e o conjunto de pacotes esperados na mesma revisão.

## Prova negativa executada

Em uma cópia isolada do projeto, com o inventário inicial, foram introduzidas as mudanças abaixo. A execução retornou falha com três dependências novas e uma exceção obsoleta. As alterações de simulação ficaram fora do repositório.

| Mudança temporária | Diagnóstico esperado e observado |
|---|---|
| Campo estático de tipo Spring ApplicationContext em PrazoResposta | DOM_SPRING identificou o tipo e a classe de domínio |
| Campo JdbcTemplate com nome qualificado em EdicaoProvaService | APP_PERSISTENCIA acusou o novo destino mesmo com exceções já existentes na classe |
| ExemploController com JdbcTemplate | API_BANCO identificou o novo controller |
| Linha adicional para PrazoResposta e a anotação Spring Service sem referência real | O inventário acusou uma exceção obsoleta |

Na AR2, outra cópia isolada recebeu as mudanças abaixo. Cada uma produziu o diagnóstico esperado. A classe sem módulo interrompe as verificações de arestas. Por isso, a aresta nova e o ciclo foram verificados em uma segunda execução, já sem essa classe.

| Mudança temporária | Diagnóstico observado |
|---|---|
| Record em identidade.contracts com campo HttpStatus | CONTRATOS com origem e destino |
| Campo do tipo Conquista em operacao.Operacao | CONTEXTO e a aresta nova operacao → gamificacao |
| Classe em com.dat.dateca.novidade | Classe sem contexto no mapa da AR2 |
| Aresta identidade → academico marcada como ALVO | Arestas ALVO formam ciclo: academico e identidade |

A verificação positiva usa o projeto sem esses exemplos e um banco MySQL isolado para a suíte completa.
