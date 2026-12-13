# Remover item não alocado da viagem

`DELETE /trips/{id}/cart-items/{itemId}` · `operationId: deleteTripCartItem` · RF-09

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. Não exige confirmação.

Remove o item da lista de não alocados sem alterar o roteiro diário nem o catálogo de locais.

## Exemplo

```bash
curl -i -X DELETE "$BASE_URL/trips/$TRIP_ID/cart-items/$ITEM_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

Resposta: `204 No Content`.

## Erros

| HTTP | Condição |
| --- | --- |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil, viagem ou item inexistente (`Cart item not found`). |
| `503` | Banco indisponível. |

Consulte também as [convenções da API](../conventions.md).
