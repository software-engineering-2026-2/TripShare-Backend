# Consultar roteiro de um dia

`GET /trips/{id}/days/{dayId}` · `operationId: getTripDay` · RF-14, RF-15

Exige ID token Firebase, perfil ativo e propriedade da viagem. `id` e `dayId` são UUIDs. Retorna `200` com `revision` e `day`. O dia inclui `id`, `date`, `departureTime`, `returnTime`, `activities` e `warnings`. Horários são locais. As atividades são ordenadas por horário de início, posição e ID, e `endsAt` é a data e hora de início mais a duração. `locationPending` indica localização indisponível. Os avisos do roteiro salvo identificam as posições afetadas e usam `OUTSIDE_DAY_WINDOW` para atividades fora da janela ou `OVERLAP` para sobreposições.

Os avisos também incluem `CONSTRAINT_VIOLATED` quando o horário salvo diverge da restrição e `ESTIMATE_PENDING` quando a estimativa está pendente. A consulta não altera dados. Identificador inválido gera `400`, falha de autenticação gera `401`, falta de permissão gera `403`, e dia ausente ou de outra viagem, viagem ou perfil inexistente gera `404`. Veja [como salvar o roteiro](save-days.md) e as [convenções](../conventions.md).
