# Definir restrição de horário de um item do carrinho

`PUT /trips/{id}/cart-items/{itemId}/time-constraint` · `operationId: updateTripCartItemTimeConstraint` · RF-12

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. Envie `Content-Type: application/json`.

Substitui integralmente a restrição de horário do item.

| `type` | `start` | `end` |
| --- | --- | --- |
| `FREE` | Ausente ou `null` | Ausente ou `null` |
| `FIXED_START` | Obrigatório | Ausente ou `null` |
| `WINDOW` | Obrigatório | Obrigatório, posterior a `start` e com intervalo maior ou igual a `durationMinutes` |

Os horários aceitam `HH:mm` ou `HH:mm:ss`, com até seis dígitos fracionários e sem fuso.

## Exemplo

```bash
curl -i -X PUT "$BASE_URL/trips/$TRIP_ID/cart-items/$ITEM_ID/time-constraint" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"type":"WINDOW","start":"14:00","end":"17:00"}'
```

Resposta `200 OK`:

```json
{
  "cartItem": {
    "id": "80000000-0000-0000-0000-000000000002",
    "dayId": null,
    "placeId": "30000000-0000-0000-0000-000000000001",
    "name": "Museu do bairro",
    "description": null,
    "latitude": null,
    "longitude": null,
    "durationMinutes": 60,
    "timeConstraint": "WINDOW",
    "constraintStart": "14:00:00",
    "constraintEnd": "17:00:00"
  },
  "warnings": ["OUTSIDE_OPENING_HOURS"]
}
```

## Aviso de horário de funcionamento

O aviso `OUTSIDE_OPENING_HOURS` não impede a gravação: a restrição é salva e o aviso é devolvido em `warnings`. Ele usa somente os horários registrados em `place_opening_hours`:

1. Local sem horários registrados ou item sem local: nunca avisa.
2. Item com dia atribuído: compara com os horários daquele dia da semana (incluindo intervalos que fecham após a meia-noite).
3. Item sem dia (carrinho global): avisa somente se nenhum dia da viagem comportar a restrição.

## Erros

| HTTP | Condição |
| --- | --- |
| `400` | Combinação inválida de tipo e horários, precisão acima de microssegundos ou janela menor que a duração do item. A restrição anterior é mantida. |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil, viagem ou item inexistente (`Cart item not found`). |
| `503` | Banco indisponível. |

Consulte também as [convenções da API](../conventions.md).
