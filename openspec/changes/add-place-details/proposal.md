# Proposal

## Why

O RF-08 está parcial. O usuário consegue descobrir lugares e consultar os locais usados numa viagem, mas ainda precisa de uma consulta individual para avaliar os dados disponíveis antes de incluir um local no roteiro.

## What Changes

- Expor detalhes por ID do catálogo ou referência externa do Feed Explorar.
- Identificar origem, informações ausentes e horários estimados.
- Acrescentar metadados à listagem de locais da viagem, preservando filtros, paginação e autorização.

## Capabilities

### New Capabilities

- `place-details` — Consulta individual e metadados de locais.

### Modified Capabilities

Nenhuma publicada em `openspec/specs`.

## Impact

Rotas `/places` e `GET /trips/{id}/places`, serviço de detalhes, DTOs, mapeamento externo e cache do cliente Foursquare. O esquema da V2 já suporta o contrato. Base de revisão em [RF-08](../../../docs/requirements/RF-08/requisitos.md).
