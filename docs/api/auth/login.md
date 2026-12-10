# Entrar

`POST /auth/login` · `operationId: login` · RF relacionado: [RF-02](../../especificacao-do-projeto.md#rf-02--autenticar-usuário-e-encerrar-sessão)

Confirma que a conta autenticada no Firebase tem perfil ativo no TripShare e devolve esse perfil. O backend não emite token nem cria sessão: a "sessão" é o próprio ID token Firebase, enviado em cada requisição.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [Autenticação](../../auth.md) · [OpenAPI: LoginRequest e User](../../openapi.yaml)

## Acesso e entrada

Exige um ID token Firebase válido em `Authorization: Bearer <token>`. O corpo JSON é obrigatório.

| Campo do body | Tipo | Obrigatório | Regra |
| --- | --- | --- | --- |
| `uuid` | String | Sim | UID do Firebase, não branco, até 128 caracteres; precisa ser igual ao UID do token. |

## Regras

1. `uuid` diferente do UID do token → `401`.
2. Não existe perfil para o UID → `404`. O frontend usa essa resposta para levar o usuário à conclusão do cadastro ([`POST /auth/register`](register.md)), conforme o fluxo alternativo 3 do RF-02.
3. Perfil suspenso → `403`.
4. Logout, redefinição de senha e mensagens de credencial incorreta ficam no Firebase/frontend; não há rota de logout no backend.

## Exemplo de chamada

```bash
curl -i -X POST "$BASE_URL/auth/login" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"uuid":"firebase-uid-alex"}'
```

## Resposta de sucesso

`200 OK`, com o perfil completo (`User`), no mesmo formato da [resposta de cadastro](register.md#resposta-de-sucesso).

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | JSON ilegível, `uuid` ausente, em branco ou acima de 128 caracteres. |
| `401` | `UID does not match the Firebase token` | `uuid` do corpo diferente do UID do token. |
| `403` | `User is suspended` | Perfil com `status = SUSPENDED`. |
| `404` | `User profile not found` | Token válido, mas sem perfil no TripShare. |

Também se aplicam os erros comuns de token (`401`) e de indisponibilidade (`503`); veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência

Somente leitura (transação `readOnly`).

## Implementação e testes

- [AuthController.login](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/AuthController.java) → [AuthService.login](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java).
- [LoginRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/LoginRequest.java) e [FirebaseAuthenticationFilter](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java).
- [AuthApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthApiTest.java): login após cadastro e prefixo `bearer` em minúsculas.
- [AuthPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthPostgresIT.java): cadastro e login contra PostgreSQL.
- [FirebaseAuthenticationFilterTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/config/FirebaseAuthenticationFilterTest.java) e [FirebaseSecurityMockMvcTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/config/FirebaseSecurityMockMvcTest.java): validação do header e do token.
