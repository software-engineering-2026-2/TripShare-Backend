# Proposal

## Why

O backend cria, edita e exclui viagens, mas ainda não permite listar as próprias viagens nem gerenciar suas paradas pela API. Completar essa base permite planejar manualmente e preparar a persistência para a futura geração de roteiros.

## What Changes

- Adicionar listagem paginada das viagens do usuário e consulta individual de viagem.
- Adicionar criação, listagem paginada, consulta individual, edição e exclusão confirmada de itinerários de uma viagem.
- Reutilizar identidade Firebase, propriedade da viagem, regras de período e catálogo opcional de locais.
- Preservar os cinco endpoints de viagens existentes e seus contratos.
- Documentar e testar as novas operações, incluindo persistência, autorização, conflitos e cascatas.
- Delimitar esta entrega do RF-001 a viagens e itinerários, conforme decisão do usuário. Dias e atividades ficam para outra branch, do RF-02 (RF-002 na especificação local). A parte de atividades do RF-001 original permanece pendente até essa entrega.
- Não incluir geração automática, APIs de locais externos, mapas ou funcionalidades sociais.

## Capabilities

### New Capabilities

- `trip-management`: Consultar e listar viagens próprias, preservando criação, edição e exclusão existentes.
- `itinerary-management`: Gerenciar paradas de uma viagem própria, seus dados, período e vínculo opcional com local existente.

### Modified Capabilities

Nenhuma. Não há specs principais cadastradas; a mudança existente `list-trip-destination-places` não será modificada.

## Impact

- Novas rotas em `/trips` e `/trips/{id}/itineraries`, DTOs, controllers, services, repositórios e métodos de alteração em `Itinerary`.
- Testes de API e integração PostgreSQL, `docs/openapi.yaml`, `docs/api/README.md`, páginas das operações e registro do recorte em `docs/especificacao-do-projeto.md` durante a implementação.
- Reutilização do esquema atual; nenhuma migration ou nova dependência prevista.
- Implementação autorizada pelo usuário na branch atual `feat/create-manage-road-maps`, como exceção explícita à convenção `US<N>`.
