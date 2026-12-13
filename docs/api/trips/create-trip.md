# Criar viagem

`POST /trips` · `operationId: createTrip` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Cria uma viagem para o perfil autenticado. A viagem guarda nome, origem, período e, opcionalmente, o destino; cada data do período ganha um dia de roteiro vazio.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: CreateTripRequest e Trip](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>`, perfil local ativo e `Content-Type: application/json`. Não recebe parâmetros de caminho ou query. O proprietário é obtido do token; não existe campo de entrada `userId`.

| Campo do body | Tipo | Obrigatório | Regra |
| --- | --- | --- | --- |
| `name` | String | Sim | Não vazio nem apenas espaços; até 120 caracteres antes de `trim()`; salvo com `trim()`. |
| `origin` | String ou `null` | Não | Cidade de partida; até 120 caracteres. Vazio ou só espaços é salvo como `null`; os demais valores com `trim()`. |
| `startDate` | Data | Sim | Formato `YYYY-MM-DD`. |
| `endDate` | Data | Sim | Igual ou posterior a `startDate`. |
| `destinationId` | UUID ou `null` | Não | Destino existente, obtido na [busca](../destinations/search-destinations.md) ou ao [salvá-lo](../destinations/create-destination.md). |

Campos desconhecidos, como os antigos `title` e `durationDays`, são ignorados.

## Regras de negócio

1. Valida o perfil e impede criação por usuário suspenso.
2. Exige as duas datas, com `endDate >= startDate`. Datas iguais representam um dia. Não há restrição que exija datas futuras.
3. Calcula `durationDays = endDate - startDate + 1`; a duração não é armazenada.
4. Grava a viagem e um dia vazio por data do período inclusivo, com saída às 08:00 e retorno às 20:00. Paradas e atividades são incluídas em operações próprias.
5. Definir o destino não cria uma parada. O [Feed Explorar](explore-trip.md) passa a usá-lo, e os locais importados pelo carrinho ficam ligados a ele.

## Exemplo de chamada

Prepare as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos):

```bash
curl -i -X POST "$BASE_URL/trips" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"name":"Europa 2027","origin":"Campina Grande","startDate":"2027-01-10","endDate":"2027-01-14","destinationId":"90000000-0000-0000-0000-000000000001"}'
```

## Resposta de sucesso

`201 Created`, com o objeto `Trip`. O controller não define header `Location`.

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

| Campo | Significado |
| --- | --- |
| `id` | UUID da viagem criada; use nas demais operações. |
| `userId` | UUID interno do perfil proprietário, não o UID Firebase. |
| `name` | Nome após remoção de espaços nas extremidades. |
| `origin` | Cidade de partida; `null` quando não informada. |
| `startDate`, `endDate` | Período da viagem. |
| `durationDays` | Total de dias do período inclusivo, sempre positivo. |
| `destination` | Destino da viagem (`id`, `name`, `municipality`, `region`, `countryCode`), ou `null`. |
| `createdAt`, `updatedAt` | Instantes de criação e última alteração. |

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Body ausente/inválido, `name` ausente ou em branco, `name`/`origin` acima de 120 caracteres, data ausente ou não desserializável, ou `destinationId` que não é UUID. |
| `400` | `End date cannot be before start date` | `endDate` anterior a `startDate`. Verificado antes do destino. |
| `404` | `Destination not found` | `destinationId` inexistente. A viagem não é criada. |

Também se aplicam `401` por autenticação, `403` por suspensão, `404` por perfil inexistente e os erros de infraestrutura `500`/`503` descritos nas [convenções](../conventions.md#erros-compartilhados).

```json
{"status":400,"message":"End date cannot be before start date"}
```

## Persistência e repetição

Grava uma linha em `trips` em uma transação. O perfil não é alterado. Repetir a requisição cria outra viagem; não há deduplicação por nome nem chave de idempotência.

## Implementação e testes

- [TripController.createTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) → [TripService.createTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java).
- [CreateTripRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/CreateTripRequest.java), [TripResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java) e [Trip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Trip.java).
- [TripApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripApiTest.java): métodos `createTrip_*` cobrem período, origem, autenticação e validações.
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): `createdTripIsPersistedWithTheNewColumns`.
- [DestinationPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/destination/DestinationPostgresIT.java): destino nas respostas, troca, destino inexistente e ordem dos erros.
- [Migração V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabela `trips` e `ck_trips_period`.
