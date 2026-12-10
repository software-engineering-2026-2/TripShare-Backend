# Excluir viagem

`DELETE /trips/{id}` · `operationId: deleteTrip` · RF relacionado: [RF-05](../../especificacao-do-projeto.md#rf-05--editar-ou-excluir-viagem)

Exclui fisicamente a viagem e todo o seu planejamento, mediante confirmação explícita do proprietário.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>`, perfil ativo e propriedade da viagem. Não recebe body.

| Parâmetro | Local | Tipo | Regra |
| --- | --- | --- | --- |
| `id` | Caminho | UUID obrigatório | Viagem existente do usuário autenticado. |
| `confirm` | Query | String obrigatória para excluir | Valor literal `true`, em minúsculas e sem espaços. |

O controller permite receber `confirm` ausente, mas o serviço rejeita a exclusão com `400`. `false`, `TRUE`, `1`, vazio ou qualquer outro valor não confirma. A propriedade da viagem é verificada antes da confirmação; por exemplo, outro proprietário recebe `403` mesmo sem `confirm`.

## Regras de negócio

A [prévia](preview-trip-deletion.md) pode ser usada para mostrar o impacto, mas não é um pré-requisito validado pelo backend. Não há token, prazo de validade ou vínculo entre uma prévia e a exclusão. A operação usa o estado atual da viagem e remove todos os seus itinerários, inclusive os que não apareceram na página consultada.

A exclusão não possui desfazer ou restauração por API. Repetir a chamada depois de uma exclusão concluída retorna `404`, sem novas exclusões.

## Exemplo de chamada

Use as [variáveis dos exemplos](../conventions.md#endereço-conteúdo-e-exemplos). Esta chamada efetivamente exclui a viagem indicada:

```bash
curl -i -X DELETE "$BASE_URL/trips/$TRIP_ID?confirm=true" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`204 No Content`, sem JSON ou outro corpo de resposta:

```http
HTTP/1.1 204 No Content
```

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Trip deletion requires explicit confirmation` | `confirm` ausente ou diferente de `true`. |
| `403` | `You do not own this trip` | Outro proprietário. |
| `404` | `Trip not found` | Viagem inexistente ou já excluída. |
| `500` | `Database operation failed` | Violação de integridade impede a exclusão, inclusive no commit. |

Também se aplicam `401` por autenticação, `403` por suspensão, `404` por perfil inexistente e `503` por indisponibilidade. UUID inválido no caminho gera `400` do framework. Veja os [erros compartilhados](../conventions.md#erros-compartilhados).

```json
{"status":400,"message":"Trip deletion requires explicit confirmation"}
```

## Efeitos no banco

A remoção de `trips` aciona as cascatas das chaves estrangeiras (`ON DELETE CASCADE`):

| Dados | Efeito |
| --- | --- |
| `itineraries` da viagem | Excluídos. |
| `itinerary_days` desses itinerários | Excluídos. |
| `activities` desses dias | Excluídas. |
| `cart_items` da viagem (carrinho global e dos dias) | Excluídos. |
| `trip_interests` (preferências da viagem) | Excluídas. |
| Perfil, catálogo `places`, lista `interests` e outras viagens | Preservados. |

A [prévia de exclusão](preview-trip-deletion.md) ainda não conta os itens do carrinho.

Tudo ocorre em uma transação. Se a exclusão ou seu commit falhar, os registros removidos pela cascata são restaurados pelo rollback. O serviço não envia mensagens ou notificações externas ao excluir a viagem.

## Implementação e testes

- [TripController.deleteTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) → [TripService.deleteTrip](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java).
- [Migração V1](../../../trip.share/src/main/resources/db/migration/V1__create_schema.sql) e [V2](../../../trip.share/src/main/resources/db/migration/V2__model_planning_requirements.sql): chaves estrangeiras com cascata.
- [TripServiceTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripServiceTest.java): confirmação explícita e autorização.
- [TripManagementPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/trip/TripManagementPostgresIT.java): `confirmedDeletionCascadesToThePlanningAndPreservesPlaces`, `failedCommitRestoresAllCascadedRows` e `routesRequireAnActiveOwner`.
- [Guia do banco: exclusão](../../database.md#exclusão).
