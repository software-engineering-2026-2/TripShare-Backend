# Proposal

## Why

O carrinho e as restrições já existem (RF-11 e RF-12). O RF-13 precisa transformar esses itens em um roteiro editável com horários, estimativas e alertas.

## What Changes

- Gerar o roteiro de um dia ou distribuir os itens globais e gerar os dias afetados da viagem.
- Prever horários e deslocamentos sem sobrepor atividades e preservar itens que não puderem ser encaixados.
- Exigir revisão atual e confirmação para regenerar dias com roteiro. Permitir editar um roteiro gerado com restrições conflitantes usando o fluxo de confirmação.

## Capabilities

### New Capabilities

- `smart-itinerary` — Geração automática e edição de seus resultados.

### Modified Capabilities

Nenhuma publicada em `openspec/specs`. O salvamento manual existente ganha, na proposta, um aviso confirmável para restrições de horário incompatíveis.

## Impact

API de dias e viagens, serviços de planejamento e salvamento manual, carrinho e revisão da viagem. A proposta reutiliza o esquema atual. Base de revisão em [RF-13](../../../docs/requirements/RF-13/requisitos.md).
