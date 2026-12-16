# Consultar roteiro de um dia

`GET /trips/{id}/days/{dayId}` · `operationId: getTripDay` · RF-14, RF-15, RF-16, RF-17

Exige ID token Firebase, perfil ativo e propriedade da viagem. `id` e `dayId` são UUIDs. Retorna `200` com `revision` e `day`. O dia inclui `id`, `date`, `departureTime`, `returnTime`, `activities` e `warnings`. Um dia sem atividades retorna `200` com `activities: []`.

## Timeline e mapa

As atividades vêm em ordem crescente de `startsAt`, com desempate por `position` e depois por `id`. Os horários são locais. Para a timeline, `durationMinutes` informa a duração e `endsAt` soma essa duração à data e hora de início, usando a data seguinte quando a atividade termina após a meia-noite. O frontend agrupa as atividades por turno a partir de `startsAt` e usa `id` para identificar a mesma atividade na timeline e no mapa.

Para o mapa do dia, `latitude` e `longitude` vêm da atividade, com as coordenadas do local do catálogo como alternativa. Quando ambas as fontes estão indisponíveis, os campos vêm `null` e `locationPending` é `true`. A atividade continua na lista e fica sem pino. A numeração das visitas segue a ordem em `activities`, começando em 1. `position` é um critério de desempate e pode divergir dessa numeração.

O modo Planejamento combina a timeline com os itens não alocados globais e do dia. O modo Dividido usa a timeline e os pontos da mesma resposta, e o modo Mapa usa os pontos do dia. Consulte a [listagem do carrinho](../trips/list-cart-items.md).

## Avisos e erros

Os avisos do roteiro salvo identificam as posições afetadas e usam `OUTSIDE_DAY_WINDOW` para atividades fora da janela ou `OVERLAP` para sobreposições.

Os avisos também incluem `CONSTRAINT_VIOLATED` quando o horário salvo diverge da restrição e `ESTIMATE_PENDING` quando a estimativa está pendente. A consulta não altera dados. Identificador inválido gera `400`, falha de autenticação gera `401`, falta de permissão gera `403`, e dia ausente ou de outra viagem, viagem ou perfil inexistente gera `404`. Veja [como salvar o roteiro](save-days.md) e as [convenções](../conventions.md).
