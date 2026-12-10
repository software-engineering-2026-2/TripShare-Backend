# Spec Delta

## Purpose

Permitir que o viajante encontre e consulte suas viagens salvas para continuar o planejamento, preservando as operações de escrita existentes.

## ADDED Requirements

### Requirement: Listar viagens próprias
O sistema SHALL oferecer `GET /trips` para perfil autenticado e ativo, retornando somente suas viagens, ordenadas por `startDate` decrescente e `id` crescente, com paginação no formato já utilizado pela API.

#### Scenario: Listagem com isolamento entre usuários
- **WHEN** um usuário ativo consulta `/trips` e existem viagens de vários proprietários
- **THEN** a resposta é `200` e contém somente suas viagens, com `id`, `name`, `origin`, `startDate`, `endDate` e `durationDays`

#### Scenario: Paginação
- **WHEN** a listagem recebe `page` e `size` válidos
- **THEN** retorna `content`, `page`, `size`, `totalElements`, `totalPages` e `last`, usando padrões `0` e `20` e limitando `size` a `100`

#### Scenario: Página vazia
- **WHEN** não existem viagens próprias ou a página está além dos resultados
- **THEN** retorna `200`, conteúdo vazio e totais coerentes

#### Scenario: Paginação inválida
- **WHEN** `page` é negativo ou `size` não é positivo
- **THEN** retorna `400`

### Requirement: Consultar viagem individual
O sistema SHALL oferecer `GET /trips/{id}` retornando os mesmos campos de viagem utilizados nas respostas de criação e edição, sem incorporar coleções de itinerários, dias ou atividades.

#### Scenario: Recuperar dados salvos
- **WHEN** o proprietário consulta uma viagem após criá-la ou editá-la
- **THEN** recebe `200` com os valores persistidos e duração inclusiva calculada a partir das datas

### Requirement: Proteger consultas de viagens
O sistema MUST exigir token Firebase válido e perfil ativo nas novas consultas; a consulta individual MUST seguir a mesma autorização por proprietário das operações existentes.

#### Scenario: Sem autenticação
- **WHEN** uma nova consulta é feita sem token válido
- **THEN** retorna `401`

#### Scenario: Perfil suspenso ou não cadastrado
- **WHEN** um token válido corresponde a perfil suspenso ou não cadastrado
- **THEN** retorna respectivamente `403` ou `404`

#### Scenario: Viagem inexistente ou alheia
- **WHEN** um perfil ativo consulta uma viagem inexistente ou pertencente a outro usuário
- **THEN** retorna respectivamente `404` ou `403`, sem dados da viagem

### Requirement: Preservar gerenciamento existente
O sistema MUST preservar os contratos existentes de criação, edição, prévia de exclusão, exclusão confirmada e consulta de locais de viagens.

#### Scenario: Regressão das operações existentes
- **WHEN** os fluxos documentados das cinco operações existentes são executados
- **THEN** mantêm respostas, autorização, conflitos de período, confirmação de exclusão e paginação já documentados
