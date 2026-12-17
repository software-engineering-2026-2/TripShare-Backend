# Spec Delta

## Purpose

Permitir ao viajante avaliar um local do roteiro ou do Feed Explorar com informações identificadas pela origem e pela disponibilidade.

## ADDED Requirements

### Requirement: Consultar por identificador do catálogo

O sistema SHALL expor `GET /places/{placeId}` para usuários autenticados com perfil ativo, consultando o catálogo por UUID.

#### Scenario: Local cadastrado
- **WHEN** o usuário consulta um UUID existente
- **THEN** recebe `200` com `placeId`, `source`, `externalId`, `name`, `category`, `placeType`, `description`, `address`, `neighborhood`, `region`, `countryCode`, `latitude`, `longitude`, `openingHours`, `openingHoursEstimated`, `estimatedDurationMinutes`, `priceLevel` e `photoUrl`
- **AND** a leitura usa somente dados locais

#### Scenario: Identificador inválido, local ausente ou perfil sem acesso
- **WHEN** o UUID é inválido ou o local inexiste
- **THEN** a rota responde respectivamente com `400` ou `404`
- **AND** autenticação e estado do perfil seguem as convenções da API

### Requirement: Consultar por referência externa

O sistema SHALL expor `GET /places/external/{source}/{externalId}` com o mesmo contrato de detalhe e cobertura inicial para `FOURSQUARE`.

#### Scenario: Catálogo tem a referência
- **WHEN** o par provedor e ID já existe no catálogo
- **THEN** retorna o detalhe persistido e seu `placeId`

#### Scenario: Referência presente apenas no provedor
- **WHEN** o Foursquare encontra um local ausente do catálogo
- **THEN** retorna `200` com `placeId: null` e a referência externa, sem cadastrar o local

#### Scenario: Referência inválida, ausente ou provedor indisponível
- **WHEN** a origem ou o ID é inválido, o provedor confirma ausência ou está indisponível
- **THEN** a rota distingue respectivamente `400`, `404` e `503`

### Requirement: Identificar disponibilidade dos dados

O sistema SHALL expor os campos opcionais indisponíveis como `null` e indicar explicitamente horários estimados.

#### Scenario: Funcionamento registrado ou estimado
- **WHEN** existem horários cadastrados
- **THEN** retorna os registros por dia da semana e abertura com `openingHoursEstimated: false`
- **AND** quando só há horário padrão do tipo, retorna esse horário com `true`; sem as duas fontes, retorna lista vazia com `false`

#### Scenario: Informações incompletas
- **WHEN** faltam preço, duração, descrição ou foto
- **THEN** retorna `null` para cada campo desconhecido

### Requirement: Enriquecer a listagem existente da viagem

O sistema SHALL acrescentar `source`, `externalId`, `category`, `neighborhood`, `photoUrl`, `priceLevel` e `estimatedDurationMinutes` aos itens de `GET /trips/{id}/places`.

#### Scenario: Listar locais usados na viagem
- **WHEN** o proprietário consulta uma página de locais
- **THEN** recebe os campos existentes e os novos metadados, preservando os filtros e a paginação
- **AND** os horários individuais são consultados pela rota de detalhe
