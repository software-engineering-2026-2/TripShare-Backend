# Salvar roteiro manual

`PUT /trips/{id}/days` · `operationId: saveTripDays` · RF-14, RF-15

Exige ID token Firebase, perfil ativo e propriedade da viagem (`id`, UUID). Envie a `revision` obtida na consulta e a lista `days`. Informe `dayId`, horários de saída e retorno e a lista completa de atividades de cada dia editado. Inclua os dias de origem e destino na mesma requisição ao mover uma atividade. As atividades omitidas dos dias enviados são removidas, salvo as indicadas em `returnToCartActivityIds`, que voltam aos não alocados. Agendar um item do carrinho consome o item na mesma transação. Um item vinculado a um dia só pode ser agendado naquele dia. Incompatibilidades de horário geram aviso `CONSTRAINT_VIOLATED`. Uma janela estruturalmente menor que a duração gera `400`.

Cada atividade informa `startsAt` e `position`. Use um único identificador de origem por atividade: `activityId` para uma atividade existente, `placeId` para um lugar do catálogo ou `cartItemId` para um item do carrinho. Para uma atividade manual, envie nome e duração, com descrição e coordenadas opcionais. A duração deve ficar entre 1 e 1440 minutos. Se o catálogo não informar a duração estimada, envie a duração. Campos opcionais omitidos podem adotar os valores do registro de origem. Coordenadas devem formar um par válido. A saída deve anteceder o retorno, horários aceitam precisão de até microssegundos e as posições de um dia devem ser distintas. Use a [limpeza confirmada](clear-day.md) para descartar todas as atividades de um dia.

Exemplo de corpo para salvar uma visita manual. Substitua `dayId` e `revision` pelos valores da consulta.

```json
{
  "revision": 0,
  "days": [
    {
      "dayId": "70000000-0000-0000-0000-000000000001",
      "departureTime": "08:00:00",
      "returnTime": "20:00:00",
      "activities": [
        {"name": "Visita ao museu", "startsAt": "10:00:00", "durationMinutes": 90, "position": 0}
      ]
    }
  ]
}
```

O sucesso retorna `200` com a revisão atualizada e os dias salvos. Sobreposição, horário fora da janela diária e violação de restrição geram `409` com avisos e um valor em `confirmation`. Para aceitar os avisos, repita o mesmo comando com a mesma revisão e o valor recebido. Se a revisão estiver desatualizada, consulte novamente o roteiro antes de reaplicar a edição. Confirmação não autoriza dados inválidos, que geram `400`. Falha de autenticação gera `401`, falta de permissão gera `403`, e recurso não encontrado para a operação gera `404`.

Todas as alterações são atômicas. Veja o [OpenAPI](../../openapi.yaml) para os schemas e as [convenções](../conventions.md) para erros compartilhados.
