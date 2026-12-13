# Listar viagens

`GET /trips` · `operationId: listTrips` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Lista somente as viagens do perfil autenticado, sem itinerários, dias ou atividades.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e paginação

Exige token Firebase válido e perfil ativo. Não recebe body nem parâmetros de caminho. O proprietário é obtido do token; não há filtro `userId`, inclusive para administradores.

`page` e `size` são opcionais, com padrões `0` e `20`. `page >= 0` e `size >= 1`; valores de `size` acima de `100` são reduzidos para `100`, inclusive no cálculo do deslocamento. Valores vazios usam o padrão; valores não inteiros retornam `400` pelo framework. Não há parâmetro de ordenação configurável.

O envelope contém `content`, `page`, `size` efetivo, `totalElements`, `totalPages` e `last`. Sem resultados, ou além da última página, retorna `200` com `content: []`, totais e `last: true`. Sem itens, `totalPages` é zero. Veja [paginação](../conventions.md#paginação).

A ordenação é fixa por `startDate` decrescente e `id` crescente.

## Exemplo

Prepare as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos).

```bash
curl -i -X GET "$BASE_URL/trips?page=0&size=20" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK`. Cada item tem os mesmos campos de [criar viagem](create-trip.md#resposta-de-sucesso), incluindo proprietário, origem, duração inclusiva, destino (ou `null`) e timestamps.

```json
{
  "content": [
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
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

## Erros

`400` com `Invalid pagination parameters` se `page < 0` ou `size < 1`. Não inteiros retornam `400` do framework.

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso, `404` por perfil ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

## Persistência e testes

Operação somente de leitura; não altera viagens nem filhos. Chamadas de páginas distintas não compartilham uma fotografia dos dados.

- [TripController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java), [TripService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java) e [TripRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/TripRepository.java).
- [TripResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java).
- [TripQueryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripQueryApiTest.java): consultas próprias, autenticação, autorização e paginação.
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): consultas de viagens persistidas.
