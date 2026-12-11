# Consultar o Feed Explorar

`GET /trips/{id}/explore` · `operationId: getTripExplore` · RF-07

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. O parâmetro `id` é o UUID da viagem. A consulta ao Foursquare ocorre após a autorização.

| Parâmetro de consulta | Regra |
| --- | --- |
| `itineraryId` | UUID opcional de uma parada da viagem. A seleção explícita usa o local dessa parada. |
| `category` | ID alfanumérico opcional da categoria no Foursquare. Espaços nas extremidades são removidos. |

Sem seleção explícita, a rota usa o destino fixo pesquisável ou, na ausência dele, a única parada pesquisável. Um local pesquisável tem um par de coordenadas ou nome e país, com região quando disponível. Se houver várias paradas pesquisáveis e faltar destino fixo pesquisável, escolha a desejada em `itineraryId`.

O Foursquare aplica a categoria informada. Quando há interesses salvos, a API verifica também se alguma categoria retornada corresponde a pelo menos um deles no mapeamento do TripShare. Sem categoria explícita, os IDs mapeados para os interesses são enviados como filtro ao Foursquare. Viagens sem preferências podem consultar qualquer categoria. A busca devolve até 50 cards na ordem do provedor. [Referência de busca do Foursquare](https://docs.foursquare.com/fsq-developers-places/reference/place-search)

## Exemplo

```bash
curl -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  "$BASE_URL/trips/$TRIP_ID/explore?itineraryId=$ITINERARY_ID"
```

Resposta `200 OK`:

```json
[
  {
    "source": "FOURSQUARE",
    "externalId": "example-place-id",
    "name": "Museu do bairro",
    "categories": [],
    "neighborhood": null,
    "photoUrl": null,
    "openingHours": [],
    "openingHoursDisplay": null,
    "estimatedDurationMinutes": null,
    "alreadyAdded": false
  }
]
```

`categories` contém objetos com `id` e `name`. `openingHours` lista intervalos com `weekday` (1 = segunda, 7 = domingo), `opensAt` e `closesAt` no formato `HH:mm`. Campos desconhecidos vêm nulos e listas indisponíveis vêm vazias. `alreadyAdded` indica a presença do mesmo local em qualquer carrinho ou atividade da viagem. Envie `source` e `externalId` para [incluir a atração](add-cart-item.md).

## Erros

| HTTP | Condição |
| --- | --- |
| `400` | `Invalid category` para categoria vazia ou inválida. UUID malformado é rejeitado pelo framework. |
| `401` | Token ausente ou inválido. |
| `403` | Perfil suspenso ou viagem alheia. |
| `404` | Perfil, viagem ou parada inexistente ou parada fora da viagem. |
| `409` | `No searchable destination for this trip` ou `Select an itinerary to explore`. |
| `503` | Fonte externa indisponível e sem resultado em cache para a consulta, ou banco indisponível. |

Uma consulta válida sem correspondências retorna `200` com `[]`. A consulta usa o cache do provedor e não importa locais no catálogo. Os erros tratados seguem as [convenções da API](../conventions.md).
