# Listar itinerários

`GET /trips/{id}/itineraries` · `operationId: listItineraries` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Lista apenas as paradas de uma viagem própria, com consulta paginada.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O serviço resolve o perfil, verifica suspensão, existência e propriedade da viagem; administradores também precisam ser proprietários. Em seguida, quando aplicável, busca o itinerário pelo par `itineraryId` e `id` da viagem. Itinerário inexistente ou pertencente a outra viagem retorna `404`, sem expor ou alterar o recurso.

`id` é o UUID da viagem no caminho. Nas operações individuais, `itineraryId` é o UUID do itinerário. UUID malformado retorna `400` do framework, cujo corpo não é padronizado.

Não recebe body.

`page` e `size` são opcionais, com padrões `0` e `20`. `page >= 0` e `size >= 1`; valores de `size` acima de `100` são reduzidos para `100`, inclusive no cálculo do deslocamento. Valores vazios usam o padrão; valores não inteiros retornam `400` pelo framework. Não há parâmetro de ordenação configurável.

O envelope contém `content`, `page`, `size` efetivo, `totalElements`, `totalPages` e `last`. Sem resultados, ou além da última página, retorna `200` com `content: []`, totais e `last: true`. Sem itens, `totalPages` é zero. Veja [paginação](../conventions.md#paginação).

A ordenação é fixa por `startDate`, `name` e `id` crescentes.

## Exemplo e resposta

```bash
curl -i -X GET "$BASE_URL/trips/$TRIP_ID/itineraries?page=0&size=20" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

`200 OK`:

```json
{
  "content": [
    {
      "id": "60000000-0000-0000-0000-000000000001",
      "tripId": "40000000-0000-0000-0000-000000000001",
      "name": "Lisboa",
      "description": null,
      "destinationId": null,
      "startDate": "2027-01-10",
      "endDate": "2027-01-12"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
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

`400` com `Invalid pagination parameters` para página negativa ou tamanho não positivo.

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

## Persistência e testes

Somente leitura; não gera dias ou atividades. A consulta usa `REPEATABLE_READ` dentro de uma única chamada e não preserva fotografia entre páginas.

- [ItineraryController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), [ItineraryService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java) e [ItineraryRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java).
- [ItineraryResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java) e [Itinerary](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java).
- [ItineraryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryApiTest.java): contrato, autorização, validação e vínculo aninhado.
- [ItineraryManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryManagementPostgresIT.java): persistência, períodos, rollback e cascatas.
- [Migration V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabelas, FKs e triggers de período.
