# Incluir uma atração na viagem

`POST /trips/{id}/cart-items` · `operationId: addTripCartItem` · RF-08

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. Envie `Content-Type: application/json`.

| Campo | Regra |
| --- | --- |
| `placeId` | UUID de um local do catálogo (`places`), nunca de um destino. É uma das duas formas de identificar o local. |
| `source`, `externalId` | Referência do [Feed Explorar](explore-trip.md). Envie ambos, com `source` igual a `FOURSQUARE`, quando usar referência externa. |
| `durationMinutes` | Inteiro obrigatório de 1 a 1440, confirmado pelo viajante. |
| `dayId` | UUID opcional de um dia da viagem. |
| `startsAt` | Horário local opcional em `HH:mm` ou `HH:mm:ss`, com até seis dígitos fracionários após os segundos e sem fuso. Exige `dayId`. |
| `confirmation` | Valor retornado no conflito, necessário para aceitar os avisos do mesmo comando. |

Informe uma única forma de identificar o local. Uma referência externa reutiliza o local do catálogo ou importa os dados disponíveis da fonte ao salvar a inclusão.

## Exemplo

```bash
curl -i "$BASE_URL/trips/$TRIP_ID/cart-items" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"source":"FOURSQUARE","externalId":"example-place-id","durationMinutes":90}'
```

| Entrada | Resposta `201 Created` |
| --- | --- |
| Sem dia e sem horário | `cartItem`, com `dayId` nulo, e `unallocatedCount` atualizado. |
| Dia sem horário | `cartItem`, vinculado ao dia, e `unallocatedCount` atualizado. |
| Dia e horário | `activity` no formato do [roteiro diário](../days/get-day.md), `revision` atualizada e `unallocatedCount` preservado. |

Para a requisição do exemplo, uma resposta possível é:

```json
{
  "cartItem": {
    "id": "80000000-0000-0000-0000-000000000001",
    "dayId": null,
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
  "unallocatedCount": 1
}
```

`unallocatedCount` conta os itens no carrinho global e nos carrinhos dos dias. Na inclusão direta, as atividades anteriores são preservadas.

## Avisos e erros

Uma inclusão gera `409` se o local já estiver em algum carrinho ou roteiro da viagem ou se a atividade gerar sobreposição ou extrapolar a janela diária. A resposta inclui `revision`, `confirmation` e `warnings`. Cada aviso tem `code` (`DUPLICATE_PLACE`, `OVERLAP` ou `OUTSIDE_DAY_WINDOW`), `dayId` e `positions`.

```json
{
  "status": 409,
  "message": "Cart item warnings require confirmation",
  "revision": 3,
  "confirmation": "valor-opaco-retornado-pela-api",
  "warnings": [{"code": "DUPLICATE_PLACE", "dayId": null, "positions": []}]
}
```

Para prosseguir, reenvie o mesmo corpo com o valor de `confirmation`. A API recalcula os avisos e verifica a confirmação antes de gravar.

| HTTP | Condição |
| --- | --- |
| `400` | Corpo, referência, horário ou duração inválidos, ou horário sem dia. |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil, viagem ou local inexistente, ou dia ausente da viagem. Os erros específicos são `Place not found` e `Day not found in this trip`. |
| `503` | Fonte externa ou banco indisponível. |

Um local importado do Foursquare guarda o destino fixo da viagem, se houver. Um local que já está no catálogo não muda.

A inclusão e a atualização do planejamento são atômicas. Consulte também as [convenções da API](../conventions.md).
