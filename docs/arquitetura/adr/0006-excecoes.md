# ADR 0006 · Aceitar o mapeamento JPA no domínio e as leituras SQL entre módulos

[Índice](../README.md) · Aceita em 21/12/2026 · Conclui a revisão prevista no [ADR 0002](0002-dependencias.md)

## Contexto

Depois da AR6, restaram 470 exceções de classe, todas com retirada prevista para a AR10. Também restavam consultas SQL a tabelas de outros módulos, que nenhum teste detectava.

| Grupo | Ocorrências | Situação |
|---|---:|---|
| Mapeamento JPA, repositórios Spring Data e SQL no pacote domain | 341 | Aceita |
| Anotações Spring no domínio: serviço, transação e autorização | 80 | Aceita |
| Paginação do Spring Data em controllers, casos de uso e serviços | 38 | Aceita |
| Caso de uso de exames que usa o repositório concreto | 1 | Aceita |
| `Question` e classes vizinhas, que mapeiam `Course` e `Professor` | 10 | A retirar |

## Decisão

**Exceções de classe.** Aceitar 460 e manter 10 como RETIRAR. As aceitas continuam no inventário, que impede novas ocorrências. As outras 10 cruzam módulos e saem na próxima mudança do modelo de Questões, trocando as associações por identificadores.

**Tabelas.** Só o módulo dono escreve em uma tabela. A leitura por outro módulo é aceita quando a consulta filtra, agrega ou pagina no banco e o contrato obrigaria a trazer os dados para a memória. Cada leitura fica registrada com o motivo.

**Relatos de questão.** Avaliações deixou de ler e concluir `questao_revisao` diretamente e usa o contrato `RelatosDeQuestao`, de Questões. Era a única escrita entre módulos.

## Alternativas consideradas

- **Separar as entidades JPA de um modelo de domínio puro.** Duplicaria cerca de 30 entidades e seus mapeamentos, com risco para provas já publicadas, sem mudar o que o aluno ou o professor veem.
- **Trocar a paginação.** O formato de `Page` faz parte da resposta de `/exames` e das amizades. Mudar exige alterar os aplicativos.
- **Substituir as leituras por contratos.** A busca do banco une cinco tabelas de três módulos com paginação e ordenação. Compor em memória perderia a paginação no banco.

## Consequências e revisão

As leituras mostram dependências que o grafo de classes não mostra: Questões → Avaliações, Questões → Aprendizado, Avisos → Acadêmico e Operação → Importação. As três primeiras têm direção contrária à de uma aresta aceita. Uma mudança nessas tabelas precisa conferir as consultas em `tabelas-entre-modulos.tsv`. Por isso, separar esses módulos em serviços ou bancos distintos exigirá antes uma projeção de leitura própria.

Rever a decisão ao separar um módulo em outro serviço, ao trocar o JPA ou se uma leitura registrada ficar lenta.
