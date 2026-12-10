# Editar o próprio perfil

`PATCH /users/me` · `operationId: updateMyProfile` · RF relacionado: [RF-03](../../especificacao-do-projeto.md#rf-03--visualizar-e-editar-perfil-do-usuário)

Atualiza nome de exibição, telefone, biografia e cidade de origem do perfil associado ao token. Como o perfil é sempre identificado pelo UID do token, não é possível editar o perfil de outra pessoa.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: UpdateUserRequest e User](../../openapi.yaml)

## Acesso e entrada

Exige ID token Firebase, perfil existente e ativo e `Content-Type: application/json`. O body é obrigatório, mas `{}` é válido. Campos ausentes ou `null` preservam os valores atuais.

| Campo do body | Tipo | Regra quando não nulo |
| --- | --- | --- |
| `name` | String | Até 120 caracteres, não pode ficar em branco (padrão `.*\S.*`); salvo com `trim()`. |
| `phone` | String | Formato E.164 (`^\+[1-9]\d{1,14}$`), até 32 caracteres. String vazia é rejeitada. |
| `bio` | String | Até 500 caracteres; salvo como enviado (string vazia é aceita). |
| `hometown` | String | Até 120 caracteres; salvo como enviado (string vazia é aceita). |

Campos desconhecidos, como `username`, `email`, `role`, `status` ou identificadores, são ignorados.

## Regras

1. Sem perfil para o UID → `404`; perfil suspenso → `403`.
2. `null` não apaga valores: não é possível remover `phone`, `bio` ou `hometown` por esta rota.
3. Qualquer violação de validação rejeita o body inteiro (`400`), sem alterar o perfil.

## Exemplo de chamada

```bash
curl -i -X PATCH "$BASE_URL/users/me" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"bio":"Mochileiro","hometown":"João Pessoa"}'
```

## Resposta de sucesso

`200 OK`, com o perfil completo (`User`) já atualizado, no formato da [resposta de cadastro](../auth/register.md#resposta-de-sucesso). É a forma atual de obter o próprio perfil além do login; não existe `GET /users/me`.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | JSON ilegível, nome em branco, tamanho excedido ou telefone fora do formato. |
| `403` | `User is suspended` | Perfil suspenso. |
| `404` | `User profile not found` | UID autenticado sem perfil local. |

Também se aplicam os erros comuns de token (`401`), `500` e `503`; veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência e concorrência

Atualiza somente `users`, em uma transação. `User` usa `@Version` internamente, mas a API não expõe versão nem precondição HTTP.

## Implementação e testes

- [UserController.updateProfile](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/UserController.java) → [UserService.updateProfile](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/UserService.java) → `User.updateProfile`.
- [UpdateUserRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/UpdateUserRequest.java).
- [UserApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/user/UserApiTest.java): edição parcial, campos proibidos ignorados, nome em branco, limites e isolamento entre usuários.
- [UserProfileApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/user/UserProfileApiTest.java): todos os campos editáveis, telefones inválidos e tentativa de editar outro perfil.
