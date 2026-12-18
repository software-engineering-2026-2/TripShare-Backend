# Índice da documentação

Use este índice para localizar a documentação relevante antes de planejar ou editar arquivos. Para entender o produto e para que serve cada funcionalidade, comece pela [especificação](especificacao-do-projeto.md); as rotas implementadas estão organizadas por operação em [api/README.md](api/README.md).

## Documentos deste diretório

| Documento | Conteúdo | Quando consultar |
| --- | --- | --- |
| [Arquitetura](arquitetura/README.md) | Visão geral do sistema (igual à do frontend), camadas do backend, caminho de uma requisição, serviços, transações e concorrência, persistência, configuração, implantação e testes, com diagramas. | Para entender como o sistema e o backend estão organizados antes de mudar uma camada ou uma integração. |
| [Especificação do projeto](especificacao-do-projeto.md) | Contexto do produto, atores, escopo, glossário, requisitos funcionais oficiais do Plano B (`RF-01`–`RF-05`, `RF-08`–`RF-17`) com a **situação de cada um no backend**, matriz RF → rotas → testes, regras de negócio e questões em aberto. | Antes de implementar, discutir escopo ou alterar comportamento. É o ponto de partida para saber o que existe e o que falta. |
| [Referência das rotas](api/README.md) | Índice das operações implementadas (autenticação, perfis, viagens, paradas, roteiros diários, Feed Explorar e inclusão no carrinho), com o RF de cada uma e uma página por método e caminho: exemplos, regras, erros e referências de implementação. | Antes de integrar, testar ou modificar uma rota. |
| [Convenções da API](api/conventions.md) | Autenticação, formatos, paginação, erros compartilhados, transações e preparação dos exemplos. | Ao interpretar o comportamento comum das rotas. |
| [OpenAPI](openapi.yaml) | Contrato estruturado das operações de autenticação, perfis, viagens, paradas, roteiros diários, Feed Explorar e carrinho. | Ao integrar clientes, conferir schemas ou validar exemplos. |
| [Guia do banco](database.md) | PostgreSQL, comandos de operação, Flyway, reset após a remodelação, seeds, modelo de planejamento (`trips → itinerary_days → activities`, carrinho `cart_items`, preferências e detalhes de locais da V2), integridade, exclusão, consultas, testes e diagrama. | Antes de alterar persistência, relacionamentos, consultas ou operações do banco. |
| [Dicionário de dados](database-dictionary.md) | Referência das tabelas das migrations `V1__create_schema.sql`, `V2__model_planning_requirements.sql`, `V3__move_itinerary_days_to_trips.sql`, `V4__separate_destinations_from_places.sql` e `V5__add_countries_and_manual_destinations.sql`, com tipos, nulabilidade, valores padrão, constraints, índices e triggers. | Para conferir definições de armazenamento e mapeamentos. |
| [Autenticação](auth.md) | Fluxo de cadastro e login com Firebase e Spring Security, validação do token e consulta ao perfil no PostgreSQL. | Para entender a autenticação ou investigar erros de login e cadastro. |
| [Plano dos RFs essenciais parciais](requirements/essential-rfs-implementation-plan.md) | Proposta de implementação de RF-01, RF-02, RF-04 e RF-08: decisões pendentes, contratos, tarefas e critérios de aceite por PR. | Antes de implementar um desses RFs. As decisões listadas ainda precisam de aprovação. |
| [Plano do RF-01](requirements/RF-01/requisitos.md) | Proposta de implementação do RF-01 (aceite dos termos): decisões, contrato, tarefas e critérios de aceite. | Ao implementar o RF-01. |
| [Plano do RF-04](requirements/RF-04/requisitos.md) | Proposta de implementação do RF-04 (destino da viagem): decisões, contrato, tarefas e critérios de aceite. | Ao implementar o RF-04. |
| [Plano do RF-08](requirements/RF-08/requisitos.md) | Plano original do RF-08 (detalhes de locais): decisões, contrato, tarefas e critérios de aceite. | Ao consultar o histórico de planejamento. |
| [Plano do RF-11](requirements/RF-11/requisitos.md) | Proposta de implementação do RF-11 (itens não alocados): decisões, contrato, tarefas e critérios de aceite. | Ao implementar o RF-11. |
| [Plano do RF-12](requirements/RF-12/requisitos.md) | Proposta de implementação do RF-12 (restrições de horário): decisões, contrato, tarefas e critérios de aceite. | Ao implementar o RF-12. |
| [Plano do RF-13](requirements/RF-13/requisitos.md) | Plano original do RF-13 (roteiro inteligente): decisões, contrato, tarefas e critérios de aceite. | Ao consultar o histórico de planejamento. |
| [Plano do RF-16](requirements/RF-16/requisitos.md) | Plano original do RF-16 (timeline e modos de visualização): decisões, contrato, tarefas e critérios de aceite. | Ao consultar o histórico de planejamento. |
| [Plano do RF-17](requirements/RF-17/requisitos.md) | Plano original do RF-17 (roteiro no mapa): decisões, contrato, tarefas e critérios de aceite. | Ao consultar o histórico de planejamento. |

## Documentação relacionada

| Documento | Conteúdo | Quando consultar |
| --- | --- | --- |
| [README do repositório](../README.md) | Visão geral, pré-requisitos, execução local/Docker, credenciais (Firebase e Foursquare), testes e scripts. | Ao configurar ou executar o backend. |
| [Instruções para agentes](../AGENTS.md) | Convenções de trabalho, skills, idioma, edição e verificação. | Antes de trabalhar no repositório. |
| [Ajuda do Spring Boot](../trip.share/HELP.md) | Referências do Spring Initializr, Docker Compose e configuração Maven. | Ao consultar referências do framework e do projeto inicial. |
| [Migrações SQL](../trip.share/src/main/resources/db/migration) | Histórico executável e versionado do esquema. | Para confirmar o comportamento atual do banco, inclusive mudanças posteriores aos guias. |

## Como interpretar

- Comece pelo documento correspondente à tarefa e siga suas referências. Para persistência, leia o guia junto com o dicionário e as migrações aplicáveis.
- Os únicos requisitos funcionais vigentes são os do Plano B (`RF-01`–`RF-05` e `RF-08`–`RF-17`), definidos na [especificação](especificacao-do-projeto.md). Identificadores antigos (`RF-001`–`RF-012`) foram descartados e não devem ser reutilizados.
- Para saber se uma funcionalidade já existe, consulte o bloco "Situação no backend" do RF e a [referência das rotas](api/README.md); não deduza a partir dos textos dos RFs, que descrevem o produto completo (frontend e backend).
- Trate propostas, critérios de aceitação iniciais e questões abertas como pendentes de validação.
- Diferencie objetivo do produto, suporte do banco e comportamento da aplicação. Uma tabela ou constraint não comprova que existe uma API implementada.
- Registre divergências entre código e documentação. O catálogo de rotas descreve o comportamento atual, incluindo limitações conhecidas, sem transformar propostas em requisitos aprovados.

## Manutenção

Atualize este índice ao adicionar, renomear, remover ou mudar substancialmente o escopo de um documento. Mantenha os detalhes nos documentos próprios. Mudanças de comportamento de rotas devem atualizar o OpenAPI, a página da operação, os testes relevantes e a situação do RF na especificação no mesmo PR.
