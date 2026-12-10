# Consultar prévia de exclusão

`GET /trips/{id}/delete-preview` · `operationId: previewTripDeletion` · RF relacionado: [RF-05](../../especificacao-do-projeto.md#rf-05--editar-ou-excluir-viagem)

Lista as paradas da viagem e informa quantos dias, atividades e itens do carrinho serão excluídos.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: DeletePreview](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>`, perfil ativo e propriedade da viagem. Não recebe body.

| Parâmetro | Local | Tipo | Regra |
| --- | --- | --- | --- |
| `id` | Caminho | UUID obrigatório | Viagem existente do usuário autenticado. |
| `page` | Query | Inteiro opcional | Começa em zero; padrão `0`; não pode ser negativo. |
| `size` | Query | Inteiro opcional | Padrão `20`; deve ser positivo; acima de `100` é ajustado para `100`. |

## Regras de consulta

- Ordenação fixa por data inicial, nome e UUID crescentes.
- A página contém itinerários. `totalElements` conta todos os itinerários da viagem, inclusive os de outras páginas.
- No nível superior, `dayCount`, `activityCount` e `cartItemCount` cobrem toda a viagem, inclusive dias fora das paradas e itens do carrinho global.
- Dentro de `content`, `dayCount` e `activityCount` contam dias e atividades no intervalo inclusivo da parada. Duas paradas sobrepostas podem contar os mesmos registros.
- Página além do total ou viagem sem itinerários retorna `200` com `content: []`, totais e `last: true`.

## Exemplo de chamada

Use as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos):

```bash
curl -i "$BASE_URL/trips/$TRIP_ID/delete-preview?page=0&size=20" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK`:

```json
{
  "content": [
    {
      "id": "60000000-0000-0000-0000-000000000001",
      "name": "Lisboa",
      "startDate": "2027-01-10",
      "endDate": "2027-01-12",
      "dayCount": 3,
      "activityCount": 5
    }
  ],
  "dayCount": 5,
  "activityCount": 9,
  "cartItemCount": 2,
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

| Campo de `content[]` | Tipo | Significado |
| --- | --- | --- |
| `id` | UUID | Identificador do itinerário afetado. |
| `name` | String | Nome do itinerário. |
| `startDate`, `endDate` | Data | Período do itinerário. |
| `dayCount` | Inteiro de 64 bits | Dias da viagem no intervalo da parada. |
| `activityCount` | Inteiro de 64 bits | Atividades em todos os dias da viagem no intervalo da parada. |

Os campos externos são os da [paginação comum](../conventions.md#paginação). Exemplo de viagem sem itinerários:

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"last":true}
```

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid pagination parameters` | `page < 0` ou `size < 1`. |
| `403` | `You do not own this trip` | Outro proprietário. |
| `404` | `Trip not found` | Viagem inexistente ou já excluída. |

Também se aplicam `401` por autenticação, `403` por suspensão, `404` por perfil inexistente e `500`/`503` de infraestrutura. UUID ou inteiros não conversíveis causam `400` do framework, sem garantia do mesmo envelope. Veja os [erros compartilhados](../conventions.md#erros-compartilhados).

## Efeitos e sequência de uso

A consulta não altera dados, não reserva a viagem para exclusão e não gera token de confirmação. Usa transação somente de leitura com isolamento `REPEATABLE_READ`, mantendo consistência entre a contagem e o conteúdo de uma chamada. Outras páginas e a futura exclusão são chamadas independentes; os dados podem mudar entre elas.

Para confirmar, chame [DELETE com `confirm=true`](delete-trip.md). O backend não exige que a prévia tenha sido consultada.

## Implementação e testes

- [TripController.previewDeletion](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) → [TripService.previewDeletion](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java).
- [TripRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/TripRepository.java): `countItineraries` e `findDeletionImpact`.
- [TripDeletePreview](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/TripDeletePreview.java).
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): `previewPaginatesItinerariesWithDayAndActivityCounts`, `previewValidatesBoundsAndIncludesTotalsOnEmptyPages` e `routesRequireAnActiveOwner`.
- [TripServiceTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripServiceTest.java): acesso de outro proprietário.
