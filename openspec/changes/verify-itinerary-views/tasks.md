# Tasks

## 1. Timeline e mapa do dia

- [x] 1.1 Estender os testes de integração do roteiro diário para gravar atividades fora da ordem de visita, consultar o dia e verificar a ordenação por início, posição e ID, bem como `durationMinutes`, `endsAt` no dia seguinte quando aplicável e `activities: []` no dia vazio.
- [x] 1.2 Testar em uma consulta a prioridade das coordenadas próprias, o fallback do catálogo e a ausência com coordenadas nulas e `locationPending: true`. Verificar que o campo `position` pode divergir da posição visual e que a rota continua restrita ao proprietário.
- [x] 1.3 Atualizar `docs/api/days/get-day.md`, `docs/api/README.md`, os campos relevantes do OpenAPI e o quadro, o corpo e a matriz de RF-16/RF-17. Conferir que Planejamento referencia o carrinho existente e que a consulta do dia fornece os pontos para Dividido e Mapa.

## 2. Integração

- [x] 2.1 Executar `./mvnw test` e `./mvnw -Pdatabase-it verify` em `trip.share`. Conferir nos testes de carrinho a disponibilidade dos não alocados globais e por dia para Planejamento.
