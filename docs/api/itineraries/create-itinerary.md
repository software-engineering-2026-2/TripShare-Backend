# Criar itinerário

`POST /trips/{id}/itineraries` · `operationId: createItinerary` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Cria uma parada manual na viagem, com destino opcional e sem gerar dias ou atividades.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O serviço resolve o perfil, verifica suspensão, existência e propriedade da viagem; administradores também precisam ser proprietários. Em seguida, quando aplicável, busca o itinerário pelo par `itineraryId` e `id` da viagem. Itinerário inexistente ou pertencente a outra viagem retorna `404`, sem expor ou alterar o recurso.

`id` é o UUID da viagem no caminho. Nas operações individuais, `itineraryId` é o UUID do itinerário. UUID malformado retorna `400` do framework, cujo corpo não é padronizado.

O body JSON é obrigatório; envie `Content-Type: application/json`.

| Campo | Tipo | Obrigatório | Regra |
| --- | --- | --- | --- |
| `name` | String | Sim | Não branco; até 120 caracteres antes de `trim()`. |
| `description` | String ou `null` | Não | Salva com `trim()`; vazia ou só espaços vira `null`. |
| `destinationId` | UUID ou `null` | Não | Deve existir em `destinations`, quando informado. |
| `startDate` | Data | Sim | `YYYY-MM-DD`; dentro da viagem. |
| `endDate` | Data | Sim | Igual ou posterior ao início, dentro da viagem. |

Campos desconhecidos são ignorados; `tripId` é obtido exclusivamente do caminho.

## Regras de negócio

O intervalo é inclusivo; datas iguais representam um dia e os limites podem coincidir com os da viagem. Itinerários podem se sobrepor. Não há exigência de datas futuras. A parada pode ter apenas nome, sem `destinationId`; um destino informado é consultado em `destinations`, sem importação nem chamada a provedor externo.

O campo `placeId`, usado antes da V4, não existe mais nesta rota. Como campos desconhecidos são ignorados, enviá-lo não gera erro e não altera o destino.

## Exemplo e resposta

```bash
curl -i -X POST "$BASE_URL/trips/$TRIP_ID/itineraries" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"name":"Lisboa","startDate":"2027-01-10","endDate":"2027-01-12"}'
```

`201 Created`, sem header `Location` definido pelo controller.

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

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Body ausente/ilegível, nome ausente/branco/acima de 120, datas ausentes ou inválidas, UUID de destino malformado. |
| `400` | `End date cannot be before start date` | Fim anterior ao início. |
| `404` | `Destination not found` | Destino informado não existe. |
| `409` | `Itinerary period must be inside the trip period` | Intervalo fora da viagem. |

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

```json
{
  "status": 409,
  "message": "Itinerary period must be inside the trip period"
}
```

## Persistência e repetição

Cria somente uma linha em `itineraries`, em transação. Não cria dias/atividades nem altera viagem ou catálogo. Erros revertem a operação. Triggers de período conhecidos também retornam `409` em corridas concorrentes; outras violações mantêm o tratamento comum. Repetir o POST cria outra parada; não há chave de idempotência.

## Implementação e testes

- [ItineraryController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), [ItineraryService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java) e [ItineraryRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java).
- [ItineraryResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java) e [Itinerary](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java).
- [ItineraryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryApiTest.java): contrato, autorização, validação e vínculo aninhado.
- [ItineraryManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryManagementPostgresIT.java): persistência, períodos, rollback e cascatas.
- [Migration V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabelas, FKs e triggers de período.
