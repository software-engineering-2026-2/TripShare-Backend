# Consultar um local do catálogo

`GET /places/{placeId}` · `operationId: getPlace` · [RF-08](../../especificacao-do-projeto.md#rf-08--consultar-detalhes-de-locais-e-atividades)

Consulta um local já cadastrado, como um local usado em uma atividade ou no carrinho. A consulta lê o catálogo e os horários cadastrados sem recorrer ao Foursquare.

[Índice das rotas](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O caminho recebe o `placeId`, um UUID no formato de 36 caracteres, com letras minúsculas ou maiúsculas. Use, por exemplo, o `id` retornado na [listagem de locais da viagem](../trips/list-trip-places.md). A operação não recebe body.

## Exemplo de chamada

```bash
curl -i "$BASE_URL/places/$PLACE_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK` retorna um detalhe:

```json
{
  "placeId": "30000000-0000-0000-0000-000000000001",
  "source": "FOURSQUARE",
  "externalId": "example-place-id",
  "name": "Museu do bairro",
  "category": "Museum",
  "placeType": "MUSEUM",
  "description": null,
  "address": "Rua Exemplo, 10",
  "neighborhood": null,
  "region": "PB",
  "countryCode": "BR",
  "latitude": -7.23,
  "longitude": -35.88,
  "openingHours": [{"weekday": 2, "opensAt": "10:00", "closesAt": "17:30"}],
  "openingHoursEstimated": false,
  "estimatedDurationMinutes": 60,
  "priceLevel": 2,
  "photoUrl": null
}
```

- `placeId` identifica o local no catálogo. `source` indica a origem, e `externalId` identifica o local nessa origem quando disponível.
- `name` é o nome do local. `category` é a categoria registrada. `placeType` é o tipo reconhecido a partir da categoria.
- `description`, `address`, `neighborhood`, `region`, `countryCode`, `latitude`, `longitude` e `photoUrl` são retornados quando disponíveis. `countryCode` tem duas letras maiúsculas e as coordenadas são dadas em graus decimais.
- `estimatedDurationMinutes` é a duração da visita, em minutos, quando cadastrada. `priceLevel` indica o nível de preço de 1 a 4, do mais barato ao mais caro.
- Os campos desconhecidos vêm como `null`. A resposta traz somente a URL da foto quando disponível.

### Horários

`openingHours` contém intervalos ordenados por dia da semana e abertura. `weekday` segue a ISO 8601 (1 = segunda-feira, 7 = domingo). As horas começam pelo formato `HH:mm`, com segundos e frações quando presentes no cadastro. Fechamento anterior à abertura indica que o intervalo termina depois da meia-noite.

Horários cadastrados têm prioridade e retornam `openingHoursEstimated: false`. Na ausência deles, um tipo reconhecido fornece horários padrão com `openingHoursEstimated: true`. O padrão pode usar `24:00` para o fim do dia. Quando o tipo também for desconhecido, a lista é vazia e o indicador é `false`.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid place ID` | Identificador com formato diferente de UUID. |
| `401` | Conforme erro de autenticação | Token ausente ou inválido. |
| `403` | `User is suspended` | Perfil suspenso. |
| `404` | `User profile not found` | Identidade autenticada sem perfil local. |
| `404` | `Place not found` | UUID válido sem registro no catálogo. |

O filtro valida a autenticação antes de a operação conferir o perfil e, em seguida, o identificador. Os erros compartilhados de infraestrutura também se aplicam.

## Implementação e testes

- [PlaceController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/PlaceController.java), [PlaceDetailService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/PlaceDetailService.java) e [PlaceDetailResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/PlaceDetailResponse.java).
- [PlaceDetailsApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/place/PlaceDetailsApiTest.java) cobre controle de acesso, identificadores, horários e valores nulos.
