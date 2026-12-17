# Design

## Context

`DailyItineraryService` ordena as atividades por horário, posição e ID. `DailyItineraryResponse.Entry` calcula `endsAt` e usa coordenadas da atividade ou do catálogo. O carrinho do RF-11 já fornece os itens globais e por dia.

## Goals / Non-Goals

**Objetivos.** Fixar o contrato atual por testes e registrar como ele atende Planejamento, Dividido e Mapa.

**Fora do escopo.** Renderização dos modos, cores, zoom e geometrias viárias.

## Decisions

- Reutilizar `GET /trips/{id}/days/{dayId}` para timeline e mapa, e `GET /trips/{id}/cart-items` para não alocados. A seleção usa o ID da atividade. A lista vem ordenada e `position` serve para desempate. O mapa usa a ordem da lista para os pontos e mantém atividades sem localização na lista.
- A proposta segue D14-1 e D14-2 do plano. Turnos são definidos no frontend pelo horário de início, e o backend pode ser marcado como atendido após a validação das respostas existentes.
- A proposta segue D15-1 a D15-3. O mapa é por dia e o frontend escolhe o provedor e liga em linha reta os pontos localizados consecutivos. Detalhes extras do catálogo podem usar RF-08 quando disponível. A definição do provedor e a adoção do traçado são decisões de produto para revisão.

## Risks / Trade-offs

- A documentação classifica RF-17 como sem rota, embora o detalhe do dia já entregue coordenadas. Corrigir quadro, seção do RF e matriz para distinguir dados da API da apresentação.
- Caso a V6 em andamento seja incorporada, conferir se a limpeza explícita de localização precisa impedir o fallback para o catálogo e registrar a regra aprovada. A validação proposta parte do comportamento atual rastreado.

## Migration Plan

A entrega consiste em testes e documentação do contrato existente.
