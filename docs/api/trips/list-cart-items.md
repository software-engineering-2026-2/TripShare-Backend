# Listar itens não alocados da viagem

`GET /trips/{id}/cart-items` · `operationId: listTripCartItems` · RF-09

A rota exige ID token Firebase, perfil ativo e propriedade da viagem.

Retorna o contador total (`unallocatedCount`), os itens do carrinho global (`global`, sem dia atribuído) e os carrinhos por dia (`days`, ordenados por data, omitindo dias sem itens). Dentro de cada lista, os itens vêm em ordem de inclusão (`createdAt`, `id`).

## Exemplo

```bash
curl -i "$BASE_URL/trips/$TRIP_ID/cart-items" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

Resposta `200 OK`:

```json
{
  "unallocatedCount": 2,
  "global": [
    {
      "id": "80000000-0000-0000-0000-000000000002",
      "dayId": null,
      "placeId": null,
      "name": "Mirante do pôr do sol",
      "description": null,
      "latitude": null,
      "longitude": null,
      "durationMinutes": 60,
      "timeConstraint": "WINDOW",
      "constraintStart": "17:00:00",
      "constraintEnd": "19:00:00"
    }
  ],
  "days": [
    {
      "dayId": "50000000-0000-0000-0000-000000000004",
      "date": "2030-01-13",
      "items": [
        {
          "id": "80000000-0000-0000-0000-000000000001",
          "dayId": "50000000-0000-0000-0000-000000000004",
          "placeId": "30000000-0000-0000-0000-000000000001",
          "name": "Vôlei de praia",
          "description": null,
          "latitude": null,
          "longitude": null,
          "durationMinutes": 60,
          "timeConstraint": "FREE",
          "constraintStart": null,
          "constraintEnd": null
        }
      ]
    }
  ]
}
```

Quando o carrinho está vazio, retorna `200 OK` com `unallocatedCount: 0`, `global: []` e `days: []`. Atividades manuais sem local devolvidas ao carrinho aparecem com `placeId: null`.

## Erros

| HTTP | Condição |
| --- | --- |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil ou viagem inexistente. |
| `503` | Banco indisponível. |

Consulte também as [convenções da API](../conventions.md).
