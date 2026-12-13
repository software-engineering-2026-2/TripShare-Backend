# Consultar viagem

`GET /trips/{id}` · `operationId: getTrip` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Recupera os dados persistidos de uma viagem própria, sem coleções de planejamento.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige token Firebase, perfil ativo e propriedade da viagem, inclusive para administradores. `id` é um UUID obrigatório no caminho. Não recebe body ou query.

O serviço verifica perfil, suspensão, existência da viagem e propriedade, nessa ordem.

## Exemplo

```bash
curl -i -X GET "$BASE_URL/trips/$TRIP_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK`, com os mesmos campos de [criar viagem](create-trip.md#resposta-de-sucesso). `durationDays` é calculado como `endDate - startDate + 1`. Para consultar paradas, use a [coleção de itinerários](../itineraries/list-itineraries.md).

```json
{
  "id": "40000000-0000-0000-0000-000000000001",
  "userId": "10000000-0000-0000-0000-000000000001",
  "name": "Europa 2027",
  "origin": "Campina Grande",
  "startDate": "2027-01-10",
  "endDate": "2027-01-14",
  "durationDays": 5,
  "destination": {
    "id": "90000000-0000-0000-0000-000000000001",
    "name": "Lisboa",
    "municipality": "Lisboa",
    "region": "Lisboa",
    "countryCode": "PT"
  },
  "createdAt": "2026-11-17T12:00:00Z",
  "updatedAt": "2026-11-17T12:00:00Z"
}
```

## Erros

`404` com `Trip not found` para viagem inexistente ou excluída; `403` com `You do not own this trip` para viagem alheia. UUID inválido retorna `400` do framework.

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

## Persistência e testes

Consulta somente de leitura; não cria ou modifica registros. Uma consulta após criação ou edição retorna os valores persistidos.

- [TripController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java), [TripService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java) e [TripRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/TripRepository.java).
- [TripResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java).
- [TripQueryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripQueryApiTest.java): consultas próprias, autenticação, autorização e paginação.
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): consultas de viagens persistidas.
