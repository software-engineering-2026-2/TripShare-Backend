# Consultar o Feed Explorar

`GET /trips/{id}/explore` · `operationId: getTripExplore` · RF-07

A rota exige ID token Firebase, perfil ativo e propriedade da viagem. O parâmetro `id` é o UUID da viagem. A consulta ao Foursquare ocorre após a autorização.

| Parâmetro de consulta | Regra |
| --- | --- |
| `itineraryId` | UUID opcional de uma parada da viagem. A seleção explícita usa o local dessa parada. |
| `category` | ID alfanumérico opcional da categoria no Foursquare. Espaços nas extremidades são removidos. |

Sem seleção explícita, a rota usa o destino fixo pesquisável ou, na ausência dele, a única parada pesquisável. Um local pesquisável tem um par de coordenadas ou nome e país, com região quando disponível. Se houver várias paradas pesquisáveis e faltar destino fixo pesquisável, escolha a desejada em `itineraryId`.

O Foursquare aplica a categoria informada. Quando há interesses salvos, a API verifica também se alguma categoria retornada corresponde a pelo menos um deles no mapeamento do TripShare. Sem categoria explícita, os IDs mapeados para os interesses são enviados como filtro ao Foursquare. Viagens sem preferências podem consultar qualquer categoria. A busca devolve até 50 cards na ordem do provedor. [Referência de busca do Foursquare](https://docs.foursquare.com/fsq-developers-places/reference/place-search)

A busca solicita somente os campos básicos (`fsq_place_id`, `name`, `latitude`, `longitude`, `categories` e `location`). Fotos e horários são campos Premium do Foursquare, cobrados por créditos, e não são pedidos.

## Tipo do estabelecimento e horários estimados

O backend infere `placeType` pelos nomes, em inglês, das categorias devolvidas pelo provedor. Vale a primeira categoria do local que corresponder a um tipo, comparando palavras inteiras e na ordem da tabela, que vai do mais específico ao mais genérico. Assim, "Fast Food Restaurant" é `SNACK_BAR` e "Beer Garden" é `BAR`. A regra fica em [`PlaceType`](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/PlaceType.java).

| `placeType` | Categorias reconhecidas (palavras do nome) | Horário padrão (`weekday`: 1 = segunda, 7 = domingo) |
| --- | --- | --- |
| `WINERY` | winery, vineyard | ter–dom, 10:00–17:00 |
| `MUSEUM` | museum | ter–dom, 09:00–17:00 |
| `CULTURAL_CENTER` | art gallery, cultural center | ter–dom, 10:00–18:00 |
| `VENUE` | theater, theatre, concert hall, music venue, opera house | todos os dias, 14:00–23:00 |
| `RELIGIOUS` | church, cathedral, temple, monastery | todos os dias, 07:00–18:00 |
| `BEACH` | beach | todos os dias, 06:00–18:00 |
| `NATURE` | trail, nature preserve, mountain, lake, waterfall, other great outdoors | todos os dias, 06:00–17:00 |
| `SNACK_BAR` | fast food, burger, hot dog, sandwich, snack place, tapiocaria, empada, food truck, food court | todos os dias, 10:00–22:00 |
| `BAR` | bar, beer garden, brewery, pub | todos os dias, 17:00–24:00 |
| `PARK` | park, plaza, garden, zoo | todos os dias, 06:00–18:00 |
| `LANDMARK` | historic, monument, scenic lookout, sculpture, public art | todos os dias, 08:00–18:00 |
| `SHOPPING_MALL` | shopping mall | seg–sáb, 10:00–22:00; dom, 14:00–20:00 |
| `MARKET` | market | seg–sáb, 07:00–18:00; dom, 07:00–13:00 |
| `RESTAURANT` | restaurant, pizzeria, churrascaria, steakhouse, buffet, diner | todos os dias, 11:00–23:00 |
| `CAFE` | café, cafe, coffee | todos os dias, 07:00–19:00 |
| `BAKERY` | bakery, pastry | todos os dias, 06:00–20:00 |
| `DESSERT` | dessert, ice cream, chocolate, candy | todos os dias, 10:00–22:00 |
| `STORE` | store, shop, retail | seg–sex, 09:00–18:00; sáb, 09:00–13:00 |

Quando há tipo, `openingHours` traz o horário padrão e `openingHoursEstimated` é `true`: o horário é uma estimativa comercial, não um horário confirmado do local. Sem tipo reconhecido, `placeType` é `null`, `openingHours` é `[]` e `openingHoursEstimated` é `false`. Os dias ausentes da lista indicam fechamento no horário padrão.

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
    "categories": [{"id": "4bf58dd8d48988d181941735", "name": "Museum"}],
    "placeType": "MUSEUM",
    "neighborhood": null,
    "photoUrl": null,
    "openingHours": [
      {"weekday": 2, "opensAt": "09:00", "closesAt": "17:00"},
      {"weekday": 3, "opensAt": "09:00", "closesAt": "17:00"},
      {"weekday": 4, "opensAt": "09:00", "closesAt": "17:00"},
      {"weekday": 5, "opensAt": "09:00", "closesAt": "17:00"},
      {"weekday": 6, "opensAt": "09:00", "closesAt": "17:00"},
      {"weekday": 7, "opensAt": "09:00", "closesAt": "17:00"}
    ],
    "openingHoursDisplay": null,
    "openingHoursEstimated": true,
    "estimatedDurationMinutes": null,
    "alreadyAdded": false
  }
]
```

`categories` contém objetos com `id` e `name`. `openingHours` lista intervalos com `weekday` (1 = segunda, 7 = domingo), `opensAt` e `closesAt` no formato `HH:mm`; `24:00` indica fechamento à meia-noite. `photoUrl` vem do catálogo quando o local já foi importado e, caso contrário, é `null`: o frontend exibe uma foto genérica conforme `placeType`. `openingHoursDisplay` é sempre `null`. Campos desconhecidos vêm nulos e listas indisponíveis vêm vazias. `alreadyAdded` indica a presença do mesmo local em qualquer carrinho ou atividade da viagem. Envie `source` e `externalId` para [incluir a atração](add-cart-item.md).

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
