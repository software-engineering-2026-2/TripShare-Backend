# Excluir itinerário

`DELETE /trips/{id}/itineraries/{itineraryId}` · `operationId: deleteItinerary` · RF relacionado: [RF-05](../../especificacao-do-projeto.md#rf-05--editar-ou-excluir-viagem)

Remove uma parada e todos os seus dias e atividades existentes, mediante confirmação explícita.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. O serviço resolve o perfil, verifica suspensão, existência e propriedade da viagem; administradores também precisam ser proprietários. Em seguida, quando aplicável, busca o itinerário pelo par `itineraryId` e `id` da viagem. Itinerário inexistente ou pertencente a outra viagem retorna `404`, sem expor ou alterar o recurso.

`id` é o UUID da viagem no caminho. Nas operações individuais, `itineraryId` é o UUID do itinerário. UUID malformado retorna `400` do framework, cujo corpo não é padronizado.

Não recebe body. A query `confirm` precisa ser a string literal `true`: ausência, vazio, `TRUE`, `false` e `1` retornam `400`. O serviço verifica a propriedade e o vínculo do itinerário antes da confirmação. Não há prévia específica de exclusão de itinerário.

## Exemplo e resposta

```bash
curl -i -X DELETE "$BASE_URL/trips/$TRIP_ID/itineraries/$ITINERARY_ID?confirm=true" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

`204 No Content`, sem corpo.

## Efeitos e repetição

A exclusão é atômica: remove `itineraries` e, por cascatas do banco, `itinerary_days` e `activities` vinculadas. Itens do carrinho (`cart_items`) atribuídos a esses dias não são apagados: voltam ao carrinho global da viagem (`itinerary_day_id` passa a `NULL`, V2). Preserva a viagem, outros itinerários e seus filhos, assim como o catálogo `places`, mesmo se a parada o referenciar. Não altera o período da viagem. Uma falha reverte a transação.

Dias e atividades podem existir no banco, embora suas APIs de gerenciamento pertençam a outra entrega. Após sucesso, consultar ou repetir a exclusão retorna `404` com `Itinerary not found`. Não há chave de idempotência nem reserva prévia dos dados.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Itinerary deletion requires explicit confirmation` | Confirmação ausente ou diferente de `true`. |
| `404` | `Itinerary not found` | Itinerário inexistente, excluído ou de outra viagem. |

Também se aplicam os [erros compartilhados](../conventions.md#erros-compartilhados): `401` por token ausente/inválido, `403` por perfil suspenso ou viagem alheia, `404` por perfil/viagem ausente e `500`/`503` de infraestrutura. Os erros tratados usam `{status, message}`; erros de conversão do framework não têm esse envelope garantido.

```json
{
  "status": 400,
  "message": "Itinerary deletion requires explicit confirmation"
}
```

## Implementação e testes

- [ItineraryController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), [ItineraryService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java) e [ItineraryRepository](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java).
- [ItineraryResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java) e [Itinerary](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java).
- [ItineraryApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryApiTest.java): contrato, autorização, validação e vínculo aninhado.
- [ItineraryManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/ItineraryManagementPostgresIT.java): persistência, períodos, rollback e cascatas.
- [Migration V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql): tabelas, FKs e triggers de período. [Migration V2](../../../trip.share/src/main/resources/db/migration/V2__model_planning_requirements.sql): `fk_cart_items_day` com `ON DELETE SET NULL`.
