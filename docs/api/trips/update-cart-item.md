# Editar item não alocado da viagem

`PATCH /trips/{id}/cart-items/{itemId}` · `operationId: updateTripCartItem` · RF-09

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. Envie `Content-Type: application/json`.

| Campo | Regra |
| --- | --- |
| `dayId` | UUID opcional de um dia da viagem. Quando nulo ou ausente, preserva o dia atual. |
| `durationMinutes` | Inteiro opcional de 1 a 1440. Quando nulo ou ausente, preserva a duração atual. Não pode exceder uma restrição `WINDOW` já definida no item. |

Alterar o item não modifica a `revision` do roteiro diário.

## Exemplo

```bash
curl -i -X PATCH "$BASE_URL/trips/$TRIP_ID/cart-items/$ITEM_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"dayId":"50000000-0000-0000-0000-000000000004","durationMinutes":90}'
```

Resposta `200 OK`:

```json
{
  "cartItem": {
    "id": "80000000-0000-0000-0000-000000000001",
    "dayId": "50000000-0000-0000-0000-000000000004",
    "placeId": "30000000-0000-0000-0000-000000000001",
    "name": "Museu do bairro",
    "description": null,
    "latitude": null,
    "longitude": null,
    "durationMinutes": 90,
    "timeConstraint": "FREE",
    "constraintStart": null,
    "constraintEnd": null
  },
  "unallocatedCount": 2
}
```

## Erros

| HTTP | Condição |
| --- | --- |
| `400` | Corpo inválido, duração fora de 1 a 1440 minutos ou maior que a janela de restrição do item. O valor anterior é mantido. |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil, viagem, item (`Cart item not found`) ou dia (`Day not found in this trip`) inexistente. |
| `503` | Banco indisponível. |

Consulte também as [convenções da API](../conventions.md).
