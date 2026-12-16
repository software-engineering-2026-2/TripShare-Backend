# Proposal

## Why

O RF-16 e o RF-17 usam dados já expostos pela consulta do dia e pelo carrinho. A documentação ainda apresenta lacunas nesses contratos e a precedência das coordenadas precisa de cobertura de regressão.

## What Changes

- Documentar e testar a ordem cronológica, o término, o dia vazio e os itens não alocados usados no planejamento.
- Documentar e testar as coordenadas próprias, o fallback para o catálogo e o tratamento de atividades sem localização.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

Nenhuma. A proposta valida o contrato atual com testes e atualiza a documentação.

## Impact

Testes da API de roteiro diário, OpenAPI e documentação de RF-16/RF-17. A apresentação da timeline e do mapa é responsabilidade do frontend. Bases de revisão em [RF-16](../../../docs/requirements/RF-16/requisitos.md) e [RF-17](../../../docs/requirements/RF-17/requisitos.md).
