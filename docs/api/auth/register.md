# Cadastrar perfil

`POST /auth/register` · `operationId: registerUser` · RF relacionado: [RF-01](../../especificacao-do-projeto.md#rf-01--cadastrar-usuário)

Cria o perfil do TripShare para uma conta que já existe no Firebase. A credencial (Google ou e-mail e senha) é criada pelo frontend no Firebase. Esta rota grava no PostgreSQL a identidade (`auth`), o perfil (`users`) e o aceite dos Termos de Uso e da Política de Privacidade (`terms_acceptances`).

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [Autenticação](../../auth.md) · [OpenAPI: RegisterRequest e User](../../openapi.yaml)

## Acesso e entrada

Exige um ID token Firebase válido em `Authorization: Bearer <token>`. **Não** exige perfil local: esta é a rota que o cria. O corpo é JSON obrigatório.

| Campo do body | Tipo | Obrigatório | Regra |
| --- | --- | --- | --- |
| `uuid` | String | Sim | UID do Firebase, até 128 caracteres; precisa ser igual ao UID do token. |
| `username` | String | Sim | Não branco, até 50 caracteres antes de `trim()`; salvo com `trim()`. Único, sem diferenciar maiúsculas e minúsculas. |
| `name` | String | Sim | Nome de exibição, não branco, até 120 caracteres antes de `trim()`; salvo com `trim()`. |
| `phone` | String | Não | Formato E.164 (`^\+[1-9]\d{1,14}$`), até 32 caracteres. |
| `bio` | String | Não | Até 500 caracteres. |
| `hometown` | String | Não | Cidade de origem, até 120 caracteres. |
| `termsOfUseVersion` | String | Sim | Versão aceita dos Termos de Uso; precisa ser idêntica à configurada no backend (inicialmente `1.0`). |
| `privacyPolicyVersion` | String | Sim | Versão aceita da Política de Privacidade; precisa ser idêntica à configurada no backend (inicialmente `1.0`). |

Campos desconhecidos são ignorados. Em especial, `email`, `role` e `status` enviados pelo cliente **não** têm efeito: o e-mail vem do token, e `role`/`status` assumem os padrões `USER`/`ACTIVE`.

## Regras

1. O `uuid` do corpo deve ser igual ao UID do token; caso contrário, `401`.
2. O token precisa conter um e-mail válido (até 254 caracteres); caso contrário, `400`.
3. UID já cadastrado, `username` em uso ou e-mail em uso (sem diferenciar maiúsculas e minúsculas) → `409`, sem gravar nada.
4. Cadastros concorrentes com os mesmos dados também resultam em `409`: a violação dos índices únicos (`uq_auth_uuid`, `uq_users_auth`, `uq_users_email`, `uq_users_username`) é traduzida para o mesmo erro, e a transação é revertida sem deixar `auth` órfão.
5. Versão ausente, `null`, vazia ou diferente da configurada → `400` com `Current terms must be accepted`, sem gravar nada. A comparação é exata: espaços nas pontas não são removidos.
6. Cada documento tem uma única versão. O frontend a mantém fixa no próprio código, e o backend a lê de `APP_LEGAL_TERMS_OF_USE_VERSION` e `APP_LEGAL_PRIVACY_POLICY_VERSION` (veja o [README](../../../README.md)). Não há rota para consultá-la.
7. Uma versão enviada como número ou booleano é convertida em texto antes da comparação; objeto ou lista invalida o corpo.
8. Havendo mais de um problema, a resposta segue esta ordem: token, corpo, UID, e-mail do token, termos e dados já cadastrados.

Contas criadas antes desta regra não têm aceite registrado e continuam funcionando.

## Exemplo de chamada

```bash
curl -i -X POST "$BASE_URL/auth/register" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"uuid":"firebase-uid-alex","username":"alex","name":"Alex Lima","hometown":"Campina Grande","termsOfUseVersion":"1.0","privacyPolicyVersion":"1.0"}'
```

## Resposta de sucesso

`201 Created`, com o perfil completo (`User`). Os aceites não fazem parte da resposta:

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
| `400` | `Current terms must be accepted` | Versão dos Termos de Uso ou da Política de Privacidade ausente ou diferente da configurada. |
| `401` | `UID does not match the Firebase token` | `uuid` do corpo diferente do UID do token. |
| `409` | `UID, email or username already registered` | UID, e-mail ou username já cadastrados, inclusive em corrida concorrente. |

Também se aplicam os erros comuns de token (`401`), `500` e `503`; veja as [convenções](../conventions.md#erros-compartilhados).

## Persistência

Uma transação insere `auth` (UID), `users` e duas linhas em `terms_acceptances`, uma por documento, com a versão aceita e a data do servidor. Se qualquer inserção falhar, todas são revertidas. Uma violação de integridade ao gravar o aceite retorna `500` com `Database operation failed`.

## Implementação e testes

- [AuthController.register](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/AuthController.java) → [AuthService.register](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java).
- [RegisterRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/RegisterRequest.java), [UserResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java) e [ApiExceptionHandler](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java).
- [LegalProperties](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/config/LegalProperties.java): versões configuradas e sua validação na inicialização.
- [AuthApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthApiTest.java): cadastro e login, e campos `email`/`role`/`status` do cliente ignorados.
- [AuthPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/AuthPostgresIT.java): duplicatas concorrentes, rollback sem `auth` órfão, rollback quando a gravação do aceite falha e mapeamentos PostgreSQL.
- [RegisterTermsApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/RegisterTermsApiTest.java): aceites gravados, versões recusadas, limites de `bio` e `hometown` e ordem dos erros.
- [RegisterConfiguredTermsApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/auth/RegisterConfiguredTermsApiTest.java) e [LegalPropertiesTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/config/LegalPropertiesTest.java): versões por variável de ambiente e configuração inválida.
