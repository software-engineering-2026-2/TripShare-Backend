# Listar lugares da viagem

`GET /trips/{id}/places` · `operationId: getTripPlaces` · RF relacionado: [RF-08](../../especificacao-do-projeto.md#rf-08--consultar-detalhes-de-locais-e-atividades)

Retorna uma página com os lugares do catálogo `places` usados pelas atividades da viagem. As cidades das paradas são destinos, não lugares, e não aparecem. Útil para montar o mapa e a lista de pontos da viagem.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: TripPlaces e Place](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>`, perfil ativo e propriedade da viagem. Não recebe body.

| Parâmetro | Local | Tipo | Regra |
| --- | --- | --- | --- |
| `id` | Caminho | UUID obrigatório | Viagem existente do usuário autenticado. |
| `page` | Query | Inteiro opcional | Padrão `0`, começando em zero; não pode ser negativo. |
| `size` | Query | Inteiro opcional | Padrão `20`; deve ser positivo; valores acima de `100` são ajustados para `100`. |

## Regras da consulta

1. Valida perfil, situação e propriedade da viagem.
2. Seleciona os lugares cujo `id` aparece em `activities.place_id` da viagem. Cada lugar aparece uma vez, mesmo se usado várias vezes.
3. Ordena por `name` crescente e UUID crescente para desempate, conforme a ordenação do banco.
4. Retorna a página e os totais. Viagem sem lugares ou página além dos resultados retorna `200` com lista vazia.

Atividades sem `place_id` não aparecem, mesmo que tenham coordenadas próprias. Não há busca, filtros ou ordenação personalizável. A operação não chama Foursquare nem `ExternalPlaceClient` e não importa lugares.

## Exemplo de chamada

Use as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos):

```bash
curl -i "$BASE_URL/trips/$TRIP_ID/places?page=0&size=20" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK`:

```json
{
  "content": [
    {
      "id": "30000000-0000-0000-0000-000000000001",
      "name": "Torre de Belém",
      "description": "Fortaleza do século XVI",
      "address": "Av. Brasília",
      "region": "Lisboa",
      "countryCode": "PT",
      "latitude": 38.691584,
      "longitude": -9.215977,
      "source": "FOURSQUARE",
      "externalId": "torre-de-belem",
      "category": "Historic Site",
      "neighborhood": "Belém",
      "photoUrl": null,
      "priceLevel": null,
      "estimatedDurationMinutes": 60
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

| Campo de `content[]` | Tipo | Pode ser `null`? | Significado |
| --- | --- | --- | --- |
| `id` | UUID | Não | Identificador do lugar no catálogo. |
| `name` | String | Não | Nome do lugar. |
| `description` | String | Sim | Descrição. |
| `address` | String | Sim | Endereço. |
| `region` | String | Sim | Região, estado ou província. |
| `countryCode` | String | Sim | Código ISO do país com duas letras maiúsculas. |
| `latitude` | Número | Sim | Latitude em graus decimais. |
| `longitude` | Número | Sim | Longitude em graus decimais. |

| `source` | String | Não | Origem dos dados do lugar. |
| `externalId` | String | Sim | Identificador na origem, quando disponível. |
| `category` | String | Sim | Categoria registrada. |
| `neighborhood` | String | Sim | Bairro registrado. |
| `photoUrl` | String | Sim | URL da foto. |
| `priceLevel` | Inteiro | Sim | Nível de preço de 1 a 4, do mais barato ao mais caro. |
| `estimatedDurationMinutes` | Inteiro | Sim | Duração cadastrada da visita, em minutos. |

Valores desconhecidos retornam `null`. O banco garante coordenadas em par (ambas nulas ou ambas preenchidas). Consulte os horários de funcionamento com o `id` do item na [rota de detalhe](../places/get-place.md).

Os demais campos são os da [paginação comum](../conventions.md#paginação). Uma página vazia pode ser:

```json
{"content":[],"page":2,"size":10,"totalElements":0,"totalPages":0,"last":true}
```

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid pagination parameters` | `page < 0` ou `size < 1`. |
| `403` | `You do not own this trip` | Viagem de outro proprietário. |
| `404` | `Trip not found` | Viagem inexistente. |

Também se aplicam `401` por autenticação, `403` por suspensão, `404` por perfil inexistente e `500`/`503` de infraestrutura. UUID ou inteiros não conversíveis geram `400` do framework; veja os [erros compartilhados](../conventions.md#erros-compartilhados).

## Efeitos e consistência

Executa em transação somente de leitura e não altera dados. Não há cache. O isolamento é o padrão do ambiente; não há garantia de fotografia única entre páginas.

## Implementação e testes

- [TripController.getTripPlaces](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) → [TripService.getPlacesTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java).
- [PlaceRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/PlaceRepository.java): `findUsedByTrip`.
- [TripPlacesResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/TripPlacesResponse.java), [PlaceResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/PlaceResponse.java) e [Place](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Place.java).
- [TripPlacesApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripPlacesApiTest.java): campos, nulos, unicidade, filtro por viagem, ordenação, paginação, limite de 100 e autorização.
- [PlaceRepositoryPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/repository/PlaceRepositoryPostgresIT.java) e `placesListsCatalogEntriesUsedByTheTrip` em [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): consulta no PostgreSQL.
