# Editar viagem

`PATCH /trips/{id}` · `operationId: updateTrip` · RF relacionado: [RF-05](../../especificacao-do-projeto.md#rf-05--editar-ou-excluir-viagem)

Atualiza nome, origem ou período da viagem do proprietário. Bloqueia mudanças de período que deixariam paradas ou dias planejados de fora.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: UpdateTripRequest, PeriodConflict e Trip](../../openapi.yaml)

## Acesso e entrada

Exige ID token Firebase, perfil ativo, propriedade da viagem e `Content-Type: application/json`. `id` é o UUID obrigatório no caminho. Não há parâmetros de query. O body é obrigatório, mas `{}` é válido; campos ausentes ou `null` preservam os valores atuais.

| Campo do body | Tipo | Regra quando não nulo |
| --- | --- | --- |
| `name` | String | Até 120 caracteres antes de `trim()`, validada pelo padrão Java `.*\S.*`; não aceita nome em branco. |
| `origin` | String | Até 120 caracteres. Vazio ou só espaços remove a origem (`null`). |
| `startDate` | Data | Substitui a data inicial; combina com o término já existente. |
| `endDate` | Data | Substitui a data final; combina com o início já existente. |
| `destinationId` | UUID | Define ou troca o destino. `null` preserva o atual; não é possível removê-lo. Paradas, roteiro, carrinho e locais já gravados não mudam. |

## Regras de período

1. O período resultante é formado pelas datas enviadas e, na falta de uma delas, pela data atual da viagem. O término não pode preceder o início.
2. Datas não podem ser removidas: `null` apenas preserva o valor atual.
3. Se o período mudou, o serviço procura itinerários com `start_date` antes do novo início ou `end_date` depois do novo término. Havendo algum, responde `409` com a lista `conflicts` e nada é alterado.
4. Se um dia que sairia do período tem atividades, itens do carrinho vinculados ou horários personalizados, a operação retorna `409` com a lista de datas ISO em `dates`. Mova ou remova atividades, desassocie os itens vinculados e restaure 08:00–20:00 conforme necessário antes de tentar novamente.
5. Dias em comum mantêm seus IDs e seu planejamento, datas adicionadas ganham dias vazios com os horários padrão e dias retirados sem planejamento são excluídos. Ajuste ou retire as paradas indicadas em `conflicts` antes de reduzir o período.

O banco reforça a regra 3 com o trigger `trg_trips_period`. Se uma corrida concorrente provocar uma violação conhecida dessa regra na gravação, o handler retorna `409` com `Adjust itineraries outside the new trip period first`, no envelope `{status, message}`, sem `conflicts`. Outras violações mantêm o tratamento comum.

## Exemplos de chamada

Use as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos). Alterar o nome:

```bash
curl -i -X PATCH "$BASE_URL/trips/$TRIP_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"name":"Europa 2027 atualizada"}'
```

Encurtar a viagem:

```bash
curl -i -X PATCH "$BASE_URL/trips/$TRIP_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"endDate":"2027-01-12"}'
```

Exemplo de resposta `409`, quando um itinerário termina depois do novo período:

```json
{
  "status": 409,
  "message": "Cannot change trip period: itineraries fall outside the new period",
  "conflicts": [
    {
      "id": "60000000-0000-0000-0000-000000000002",
      "name": "Porto",
      "startDate": "2027-01-12",
      "endDate": "2027-01-14"
    }
  ]
}
```

`conflicts` é ordenado por data inicial, nome e UUID.

## Resposta de sucesso

`200 OK`, com todos os campos de `Trip`, não apenas os alterados. O significado dos campos é o mesmo da [resposta de criação](create-trip.md#resposta-de-sucesso).

```json
{
  "id": "40000000-0000-0000-0000-000000000001",
  "userId": "10000000-0000-0000-0000-000000000001",
  "name": "Europa 2027 atualizada",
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
  "updatedAt": "2026-11-17T12:10:00Z"
}
```

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Falha de JSON/DTO, nome em branco, campo acima de 120 caracteres ou `destinationId` que não é UUID. |
| `400` | `End date cannot be before start date` | Período resultante com término anterior ao início. |
| `404` | `Destination not found` | `destinationId` inexistente. Verificado depois do período; nenhum campo é alterado. |
| `409` | `Cannot change trip period: itineraries fall outside the new period` | Itinerários ficariam fora do novo período; resposta inclui `conflicts`. |
| `409` | Conflito com dias planejados | A resposta inclui `dates` e preserva a viagem e o planejamento. |
| `409` | `Adjust itineraries outside the new trip period first` | Violação conhecida de período detectada pelo banco, inclusive em corrida concorrente; sem `conflicts`. |

Também se aplicam os erros comuns `401`, `403`, `404` para perfil/viagem, `500` e `503`. UUID inválido no caminho gera `400` do framework; veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência e concorrência

Atualiza somente `trips`, em uma transação. `Trip` usa `@Version` internamente, mas a API não expõe versão ou precondição HTTP. Não há resposta `409` específica para concorrência otimista; o `409` acima é de negócio.

## Implementação e testes

- [TripController.updateTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) → [TripService.updateTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java).
- [UpdateTripRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/UpdateTripRequest.java), [ItineraryConflict](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryConflict.java) e [TripRepository.findItinerariesOutsidePeriod](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/TripRepository.java).
- [TripApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripApiTest.java): métodos `patchTrip_*` para campos, origem, período, permissão e conflitos.
- [TripServiceTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripServiceTest.java): conflito rejeitado antes de salvar e período inalterado sem consulta de conflitos.
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): `periodChangeThatLeavesItinerariesOutsideReturnsConflict`.
- [DestinationPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/destination/DestinationPostgresIT.java): destino nas respostas, troca, destino inexistente e ordem dos erros.
- [Migração V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): trigger `validate_trip_period`.
