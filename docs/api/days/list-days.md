# Listar dias da viagem

`GET /trips/{id}/days` · `operationId: listTripDays` · RF-12

Exige ID token Firebase, perfil ativo e propriedade da viagem (`id`, UUID). Retorna `200` com a revisão do roteiro e todos os dias em ordem de data. Cada dia tem `id`, `date` (ISO 8601), `departureTime`, `returnTime` (horários locais) e `activityCount`. A lista inclui os dias vazios. A viagem tem um dia por data do período inclusivo, independentemente das paradas.

A consulta não altera dados. UUID inválido gera `400`, falha de autenticação gera `401`, falta de permissão gera `403`, e viagem ou perfil inexistente gera `404`. Consulte as [convenções](../conventions.md) para erros compartilhados e o [detalhe do dia](get-day.md) para carregar atividades.
