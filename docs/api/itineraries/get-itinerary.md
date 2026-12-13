# Consultar itinerário

`GET /trips/{id}/itineraries/{itineraryId}` · `operationId: getItinerary` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Consulta uma parada específica vinculada à viagem autorizada.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O serviço resolve o perfil, verifica suspensão, existência e propriedade da viagem; administradores também precisam ser proprietários. Em seguida, quando aplicável, busca o itinerário pelo par `itineraryId` e `id` da viagem. Itinerário inexistente ou pertencente a outra viagem retorna `404`, sem expor ou alterar o recurso.

`id` é o UUID da viagem no caminho. Nas operações individuais, `itineraryId` é o UUID do itinerário. UUID malformado retorna `400` do framework, cujo corpo não é padronizado.

Não recebe body ou query.

## Exemplo e resposta

Prepare também `ITINERARY_ID` com o `id` retornado na criação.

```bash
curl -i -X GET "$BASE_URL/trips/$TRIP_ID/itineraries/$ITINERARY_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

`200 OK`:

```json
{
  "id": "60000000-0000-0000-0000-000000000001",
  "tripId": "40000000-0000-0000-0000-000000000001",
  "name": "Lisboa",
  "description": null,
  "destinationId": null,
  "startDate": "2027-01-10",
  "endDate": "2027-01-12"
}
```

| Campo da resposta | Significado |
| --- | --- |
| `id` | UUID do itinerário. |
| `tripId` | UUID da viagem; vínculo imutável. |
| `name` | Nome salvo com `trim()`. |
| `description` | Texto salvo com `trim()`; `null` quando não informado ou vazio. |
| `destinationId` | UUID do destino em `destinations`, ou `null`; não é um ID externo nem o UUID de um local. |
| `startDate`, `endDate` | Datas inclusivas `YYYY-MM-DD`. |

A resposta não incorpora dias, atividades ou dados completos do destino; não inclui timestamps.

## Erros

`404` com `Itinerary not found` se o itinerário não existir, tiver sido excluído ou pertencer a outra viagem. A viagem é autorizada antes dessa consulta: viagem alheia retorna `403` mesmo quando o itinerário não existe.

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

## Persistência e testes

Consulta somente de leitura; retorna dados salvos após criação/edição. Nenhum filho é criado ou alterado.

- [ItineraryController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), [ItineraryService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java) e [ItineraryRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java).
- [ItineraryResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java) e [Itinerary](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java).
- [ItineraryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryApiTest.java): contrato, autorização, validação e vínculo aninhado.
- [ItineraryManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryManagementPostgresIT.java): persistência, períodos, rollback e cascatas.
- [Migration V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabelas, FKs e triggers de período.
