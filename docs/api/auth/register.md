# Cadastrar perfil

`POST /auth/register` · `operationId: registerUser` · RF relacionado: [RF-01](../../especificacao-do-projeto.md#rf-01--cadastrar-usuário)

Cria o perfil do TripShare para uma conta que já existe no Firebase. A credencial (Google ou e-mail e senha) é criada pelo frontend no Firebase. Esta rota grava apenas a identidade (`auth`) e o perfil (`users`) no PostgreSQL.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [Autenticação](../../auth.md) · [OpenAPI: RegisterRequest e User](../../openapi.yaml)

## Acesso e entrada

Exige um ID token Firebase válido em `Authorization: Bearer <token>`. **Não** exige perfil local: esta é a rota que o cria. O corpo é JSON obrigatório.

| Campo do body | Tipo | Obrigatório | Regra |
| --- | --- | --- | --- |
| `uuid` | String | Sim | UID do Firebase, até 128 caracteres; precisa ser igual ao UID do token. |
| `username` | String | Sim | Não branco, até 50 caracteres antes de `trim()`; salvo com `trim()`. Único, sem diferenciar maiúsculas e minúsculas. |
| `name` | String | Sim | Nome de exibição, não branco, até 120 caracteres antes de `trim()`; salvo com `trim()`. |
| `phone` | String | Não | Formato E.164 (`^\+[1-9]\d{1,14}$`), até 32 caracteres. |
| `bio` | String | Não | Sem limite de tamanho no DTO (coluna `text`). |
| `hometown` | String | Não | Cidade de origem; sem limite de tamanho no DTO (coluna `text`). |

Campos desconhecidos são ignorados. Em especial, `email`, `role` e `status` enviados pelo cliente **não** têm efeito: o e-mail vem do token, e `role`/`status` assumem os padrões `USER`/`ACTIVE`.

## Regras

1. O `uuid` do corpo deve ser igual ao UID do token; caso contrário, `401`.
2. O token precisa conter um e-mail válido (até 254 caracteres); caso contrário, `400`.
3. UID já cadastrado, `username` em uso ou e-mail em uso (sem diferenciar maiúsculas e minúsculas) → `409`, sem gravar nada.
4. Cadastros concorrentes com os mesmos dados também resultam em `409`: a violação dos índices únicos (`uq_auth_uuid`, `uq_users_auth`, `uq_users_email`, `uq_users_username`) é traduzida para o mesmo erro, e a transação é revertida sem deixar `auth` órfão.
5. O aceite dos termos de uso, previsto no RF-01, **não** é recebido nem persistido (ver [questões em aberto](../../especificacao-do-projeto.md#12-questões-em-aberto-e-divergências)).

## Exemplo de chamada

```bash
curl -i -X POST "$BASE_URL/auth/register" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"uuid":"firebase-uid-alex","username":"alex","name":"Alex Lima","hometown":"Campina Grande"}'
```

## Resposta de sucesso

`201 Created`, com o perfil completo (`User`):

```json
{
  "id": "10000000-0000-0000-0000-000000000001",
  "authId": "00000000-0000-0000-0000-000000000001",
  "uuid": "firebase-uid-alex",
  "username": "alex",
  "name": "Alex Lima",
  "email": "alex@example.invalid",
  "phone": null,
  "bio": null,
  "hometown": "Campina Grande",
  "role": "USER",
  "status": "ACTIVE",
  "createdAt": "2026-11-17T12:00:00Z",
  "updatedAt": "2026-11-17T12:00:00Z"
}
```

| Campo | Significado |
| --- | --- |
| `id` | UUID do perfil (`users.id`). É o identificador usado em `GET /users/{id}` e como `userId` nas viagens. |
| `authId` | UUID da identidade interna (`auth.id`). |
| `uuid` | UID do Firebase (`auth.uuid`), uma string opaca, não um UUID. |
| `email` | E-mail extraído do token Firebase. |
| `role` / `status` | `USER` ou `ADMIN` / `ACTIVE` ou `SUSPENDED`. |

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | JSON ilegível, campo obrigatório ausente ou em branco, tamanho excedido ou telefone fora do formato. |
| `400` | `Firebase token must contain a valid email` | Token sem e-mail ou com e-mail inválido. |
| `401` | `UID does not match the Firebase token` | `uuid` do corpo diferente do UID do token. |
| `409` | `UID, email or username already registered` | UID, e-mail ou username já cadastrados, inclusive em corrida concorrente. |

Também se aplicam os erros comuns de token (`401`), `500` e `503`; veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência

Uma transação insere `auth` (UID) e depois `users`. Se a inserção do perfil falhar, a de `auth` é revertida.

## Implementação e testes

- [AuthController.register](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/AuthController.java) → [AuthService.register](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java).
- [RegisterRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/RegisterRequest.java), [UserResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java) e [ApiExceptionHandler](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java).
- [AuthApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthApiTest.java): cadastro e login, e campos `email`/`role`/`status` do cliente ignorados.
- [AuthPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthPostgresIT.java): duplicatas concorrentes, rollback sem `auth` órfão e mapeamentos PostgreSQL.
