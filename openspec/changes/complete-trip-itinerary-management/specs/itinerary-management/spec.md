# Spec Delta

## Purpose

Permitir ao proprietário organizar as paradas de uma viagem e manter seus dados e períodos, preparando a base para o futuro gerenciamento de dias e atividades.

## ADDED Requirements

### Requirement: Criar itinerário
O sistema SHALL oferecer `POST /trips/{id}/itineraries`, com `name`, `startDate` e `endDate` obrigatórios; `description` e `placeId` opcionais. Uma criação válida MUST retornar `201` com o itinerário salvo e não criar dias ou atividades.

#### Scenario: Criar parada manual
- **WHEN** o proprietário envia nome válido e período contido na viagem, sem `placeId`
- **THEN** recebe `id`, `tripId`, `name`, `description`, `startDate`, `endDate` e `placeId` nulo, e nenhum dia ou atividade é criado

#### Scenario: Vincular local existente
- **WHEN** envia `placeId` de um local existente no catálogo
- **THEN** o itinerário salvo referencia esse local, sem consultar provedores externos

#### Scenario: Local inexistente
- **WHEN** envia `placeId` válido em formato, mas inexistente
- **THEN** recebe `404` e nenhum itinerário é criado

### Requirement: Validar dados e períodos
O sistema MUST rejeitar nome vazio ou maior que 120 caracteres, datas obrigatórias ausentes e fim anterior ao início com `400`; período fora da viagem MUST retornar `409`. Itinerários da mesma viagem SHALL poder se sobrepor.

#### Scenario: Período inválido
- **WHEN** a criação tem fim anterior ao início ou omite uma data obrigatória
- **THEN** retorna `400` sem persistir alterações

#### Scenario: Período fora da viagem
- **WHEN** a criação ou edição resulta em datas fora do intervalo inclusivo da viagem
- **THEN** retorna `409` sem persistir alterações

#### Scenario: Paradas sobrepostas
- **WHEN** duas paradas válidas compartilham uma data dentro do período da viagem
- **THEN** ambas são aceitas

### Requirement: Consultar itinerários da viagem
O sistema SHALL oferecer `GET /trips/{id}/itineraries` paginado, ordenado por `startDate`, `name` e `id` crescentes, e `GET /trips/{id}/itineraries/{itineraryId}` individual. Os itens MUST conter os campos retornados na criação, sem dias ou atividades.

#### Scenario: Listagem paginada
- **WHEN** o proprietário consulta a coleção
- **THEN** recebe `200` com apenas itinerários da viagem e o envelope de paginação existente, padrões `page=0`, `size=20`, limite `100`, parâmetros inválidos com `400` e páginas sem resultados vazias

#### Scenario: Consultar parada salva
- **WHEN** o proprietário consulta um itinerário existente da viagem
- **THEN** recebe `200` com os dados persistidos

### Requirement: Editar itinerário
O sistema SHALL oferecer `PATCH /trips/{id}/itineraries/{itineraryId}` retornando `200`. Campos omitidos ou nulos MUST permanecer inalterados; `description` vazia MUST limpar a descrição. Nome e descrição SHALL ser aparados. O vínculo com a viagem MUST permanecer imutável.

#### Scenario: Atualização parcial
- **WHEN** o proprietário altera apenas o nome ou envia `{}`
- **THEN** recebe o itinerário salvo com os demais campos preservados

#### Scenario: Limpar descrição
- **WHEN** envia `description` vazia ou somente com espaços
- **THEN** a descrição persistida passa a ser nula

#### Scenario: Substituir local
- **WHEN** envia outro `placeId` existente
- **THEN** o vínculo é substituído; omissão ou valor nulo preserva o vínculo atual

#### Scenario: Dias existentes fora do novo período
- **WHEN** um ajuste de período deixaria dias já persistidos fora do itinerário
- **THEN** retorna `409` sem remover ou alterar esses dias nem o itinerário

### Requirement: Excluir itinerário mediante confirmação
O sistema SHALL oferecer `DELETE /trips/{id}/itineraries/{itineraryId}?confirm=true` retornando `204`. A exclusão MUST remover também dias e atividades vinculados, quando existentes, preservando outros itinerários e o catálogo de locais.

#### Scenario: Confirmação ausente
- **WHEN** o proprietário solicita exclusão sem o valor literal `confirm=true`
- **THEN** recebe `400` e nenhum dado é removido

#### Scenario: Exclusão confirmada
- **WHEN** confirma a exclusão de um itinerário existente
- **THEN** o itinerário e seus filhos são removidos atomicamente, e uma nova consulta retorna `404`

### Requirement: Autorizar recursos aninhados
Todas as operações MUST exigir token válido, perfil ativo e propriedade da viagem, sem exceção para administradores. Identificador de itinerário inexistente ou não vinculado à viagem autorizada MUST retornar `404`.

#### Scenario: Acesso sem identidade ou com perfil inválido
- **WHEN** a chamada tem token ausente ou inválido, perfil suspenso ou perfil não cadastrado
- **THEN** retorna respectivamente `401`, `403` ou `404`

#### Scenario: Viagem inexistente ou de outro usuário
- **WHEN** um perfil ativo usa viagem inexistente ou alheia
- **THEN** retorna respectivamente `404` ou `403`, sem ler ou modificar o itinerário

#### Scenario: Troca de identificadores aninhados
- **WHEN** o proprietário usa sua viagem no caminho e um itinerário de outra viagem
- **THEN** recebe `404` e o recurso permanece inalterado
