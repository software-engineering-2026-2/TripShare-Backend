# Proposal

## Why

O TripShare já registra viagens e paradas, mas ainda não cria nem expõe o roteiro de cada dia. Os RF-12 e RF-13 permitem que o proprietário monte esse roteiro à mão e mantenha o planejamento quando o período mudar.

## What Changes

- Criar um roteiro vazio por data da viagem, com saída às 08:00 e retorno às 20:00.
- Preservar os dias que permanecem no período, criar os novos e bloquear a remoção de dias com planejamento.
- **BREAKING** Excluir uma parada passa a preservar o roteiro diário da viagem. A exclusão da viagem continua removendo todo o planejamento.
- Consultar, editar e salvar roteiros privados, com atividades manuais, locais do catálogo e itens do carrinho. Permitir mover atividades entre dias ou devolvê-las aos não alocados.
- Avisar sobre sobreposições e atividades fora do intervalo diário. Exigir confirmação para salvar com avisos ou limpar um dia.
- Manter geração inteligente, feed, visualizações e gerenciamento geral do carrinho fora desta entrega.

## Capabilities

### New Capabilities

- `manual-daily-itinerary`: ciclo de vida dos dias da viagem e montagem manual do roteiro diário.

### Modified Capabilities

## Impact

Criação e edição de viagens, persistência de dias e atividades, integração pontual com o carrinho, novas operações de roteiro e documentação da API.
