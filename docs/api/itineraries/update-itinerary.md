# Editar itinerário

`PATCH /trips/{id}/itineraries/{itineraryId}` · `operationId: updateItinerary` · RF relacionado: [RF-05](../../especificacao-do-projeto.md#rf-05--editar-ou-excluir-viagem)

Altera parcialmente uma parada, preservando sua viagem e a integridade dos períodos.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O serviço resolve o perfil, verifica suspensão, existência e propriedade da viagem; administradores também precisam ser proprietários. Em seguida, quando aplicável, busca o itinerário pelo par `itineraryId` e `id` da viagem. Itinerário inexistente ou pertencente a outra viagem retorna `404`, sem expor ou alterar o recurso.

`id` é o UUID da viagem no caminho. Nas operações individuais, `itineraryId` é o UUID do itinerário. UUID malformado retorna `400` do framework, cujo corpo não é padronizado.

Exige `Content-Type: application/json` e body; `{}` é aceito. Campos ausentes ou `null` preservam os valores atuais. Não recebe query.

| Campo | Regra quando não nulo |
| --- | --- |
| `name` | Até 120 caracteres antes de `trim()`, padrão Java `(?s).*\S.*`, não branco (aceita quebras de linha com conteúdo não branco). |
| `description` | Salva com `trim()`; vazia ou apenas espaços remove a descrição, salvando `null`. |
| `placeId` | Substitui por local existente; não chama provedor externo. |
| `startDate`, `endDate` | Datas `YYYY-MM-DD`; combinadas com o valor atual quando apenas uma é enviada. |

Não é possível remover o vínculo de local enviando `null`: ele preserva o valor. `tripId` não é editável; campos desconhecidos são ignorados.

## Regras de período

O período efetivo precisa ter fim igual ou posterior ao início, ficar inteiramente dentro da viagem e conter todos os dias já persistidos do itinerário. Os limites são inclusivos. Paradas podem se sobrepor. Nenhum filho é movido, truncado ou removido automaticamente: ajuste os dados existentes antes de reduzir o intervalo. Ampliar o período não gera dias ou atividades.

## Exemplo e resposta

```bash
curl -i -X PATCH "$BASE_URL/trips/$TRIP_ID/itineraries/$ITINERARY_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"name":"Lisboa histórica","description":""}'
```

`200 OK`, com todos os campos, inclusive os preservados:

```json
{
  "id": "60000000-0000-0000-0000-000000000001",
  "tripId": "40000000-0000-0000-0000-000000000001",
  "name": "Lisboa histórica",
  "description": null,
  "placeId": null,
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
| `placeId` | UUID do lugar existente no catálogo, ou `null`; não é um ID externo. |
| `startDate`, `endDate` | Datas inclusivas `YYYY-MM-DD`. |

A resposta não incorpora dias, atividades ou dados completos do lugar; não inclui timestamps.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Body ausente/inválido, nome branco/acima de 120, data ou UUID de local inválido. |
| `400` | `End date cannot be before start date` | Período efetivo invertido. |
| `404` | `Itinerary not found` | Itinerário ausente ou de outra viagem. |
| `404` | `Place not found` | Novo local não existe. |
| `409` | `Itinerary period must be inside the trip period` | Período efetivo fora da viagem. |
| `409` | `Remove itinerary days outside the new itinerary period first` | Dias existentes ficariam fora do novo período. |

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

## Persistência e concorrência

Atualiza somente `itineraries`, em transação. Qualquer conflito reverte as alterações; preserva filhos, viagem e catálogo. Triggers conhecidos de período também retornam `409` em corridas concorrentes; não há lista `conflicts` nessas respostas. Não há `ETag`, `If-Match` ou promessa de detecção de toda edição concorrente. Repetir com os mesmos valores retorna `200`.

## Implementação e testes

- [ItineraryController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), [ItineraryService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java) e [ItineraryRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java).
- [ItineraryResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java) e [Itinerary](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java).
- [ItineraryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryApiTest.java): contrato, autorização, validação e vínculo aninhado.
- [ItineraryManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryManagementPostgresIT.java): persistência, períodos, rollback e cascatas.
- [Migration V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabelas, FKs e triggers de período.
