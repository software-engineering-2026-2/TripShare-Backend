# Consultar perfil público

`GET /users/{id}` · `operationId: getPublicProfile` · RF relacionado: [RF-03](../../especificacao-do-projeto.md#rf-03--visualizar-e-editar-perfil-do-usuário)

Devolve apenas as informações públicas de um perfil, sem e-mail, telefone ou dados internos.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: UserPublic](../../openapi.yaml)

## Acesso e entrada

Exige um ID token Firebase válido. O solicitante **não** precisa ter perfil local nem ser o dono do perfil consultado. `id` é o UUID do perfil (`users.id`, o mesmo `id` devolvido no cadastro e o `userId` das viagens), não o UID do Firebase. Não há body nem query.

## Regras

1. Perfil inexistente → `404`.
2. Perfil suspenso → `403`; dados de contas suspensas não são expostos.
3. A resposta contém somente `username`, `name`, `bio` e `hometown`.

## Exemplo de chamada

```bash
export USER_ID='10000000-0000-0000-0000-000000000001'
curl -i "$BASE_URL/users/$USER_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK`:

```json
{
  "username": "alex",
  "name": "Alex Lima",
  "bio": "Mochileiro",
  "hometown": "Campina Grande"
}
```

`bio` e `hometown` podem ser `null`.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `403` | `User is suspended` | Perfil consultado está suspenso. |
| `404` | `User profile not found` | Não existe perfil com esse `id`. |

UUID inválido no caminho gera `400` do framework. Também se aplicam os erros comuns de token (`401`) e `503`; veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência

Somente leitura (transação `readOnly`).

## Implementação e testes

- [UserController.getPublicInfoProfile](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/UserController.java) → [UserService.getPublicInfoProfile](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/UserService.java).
- [UserPublicResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/UserPublicResponse.java).
- [UserProfileApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/user/UserProfileApiTest.java): `getPublicProfile_*` (somente campos públicos, reflete atualizações).
