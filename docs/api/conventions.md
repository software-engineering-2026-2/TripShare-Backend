# Convenções das rotas

[Índice das rotas](README.md) · [Contrato OpenAPI](../openapi.yaml)

## Endereço, conteúdo e exemplos

A URL local padrão é `http://localhost:8080`, sem prefixo `/api` ou versão no caminho. Use a URL configurada no ambiente quando ela for diferente. Em ambientes publicados, envie credenciais por HTTPS.

`POST` e `PATCH` recebem `Content-Type: application/json`. As respostas documentadas com corpo usam JSON. A exclusão bem-sucedida retorna `204`, sem corpo. Datas civis usam `YYYY-MM-DD`; instantes usam ISO 8601, como `2026-11-17T12:00:00Z`. Identificadores internos são UUIDs; o UID do Firebase é uma string distinta do UUID do perfil.

Para executar os exemplos das páginas, prepare estas variáveis no terminal, substituindo os valores ilustrativos:

```bash
export BASE_URL='http://localhost:8080'
export FIREBASE_ID_TOKEN='SUBSTITUA_PELO_ID_TOKEN'
export TRIP_ID='40000000-0000-0000-0000-000000000001'
export ITINERARY_ID='60000000-0000-0000-0000-000000000001'
```

Para operações sobre uma viagem existente, `TRIP_ID` deve pertencer ao perfil autenticado. Após criar uma viagem, use o `id` retornado. Os exemplos de resposta são ilustrativos, não registros garantidos de um seed.

## Autenticação e autorização

Todas as operações exigem `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>`, inclusive `POST /auth/register`, `POST /auth/login` e `GET /users/{id}`: não há rota pública. O backend valida o token em cada requisição, sem sessão HTTP. O prefixo Bearer é aceito sem distinção entre maiúsculas e minúsculas. O backend não emite outro token.

Exigência de perfil local por grupo de rotas:

| Rotas | Perfil do solicitante |
| --- | --- |
| `POST /auth/register` | Não pode existir ainda; a rota o cria. O `uuid` do corpo deve coincidir com o UID do token. |
| `POST /auth/login` | Deve existir e estar ativo. O `uuid` do corpo deve coincidir com o UID do token. |
| `GET /users/{id}` | Não é verificado; basta um token válido. O perfil consultado não pode estar suspenso. |
| `PATCH /users/me`, rotas `/destinations`, `/trips` e de itinerários | Deve existir e estar ativo. Em `/destinations`, é verificado antes dos parâmetros e campos. |

Nas rotas de viagens e itinerários, perfil inexistente retorna `404` e perfil suspenso retorna `403`. Na criação de viagem, esse perfil se torna o proprietário. Na listagem de viagens, a consulta é limitada a esse proprietário. Nas operações sobre uma viagem, o serviço verifica o perfil, sua situação, a existência da viagem e sua propriedade, nessa ordem. Não há exceção para administradores acessarem viagens alheias.

Nos itinerários, após autorizar a viagem, a busca usa o identificador do itinerário e o da viagem juntos. Itinerário inexistente ou de outra viagem retorna `404` com `Itinerary not found`. O vínculo com a viagem é imutável.

O filtro de autenticação executa antes do controller. Portanto, uma chamada sem token pode retornar `401` mesmo que também tenha corpo ou parâmetros inválidos. Após o filtro, conversão de parâmetros e validação do body podem falhar antes das regras de serviço.

Veja o [fluxo de autenticação](../auth.md) para os detalhes do Firebase.

## Valores ausentes, nulos e vazios

As regras desta seção valem para as rotas de viagens e itinerários. Para cadastro e perfil, veja [cadastrar perfil](auth/register.md#acesso-e-entrada) e [editar o próprio perfil](users/update-my-profile.md#acesso-e-entrada).

Na criação da viagem, `name`, `startDate` e `endDate` não podem estar ausentes ou nulos; `origin` e `destinationId` são opcionais. Veja [criar viagem](trips/create-trip.md).

No PATCH, os campos ausentes ou `null` não substituem os valores existentes. Não é possível apagar datas nem o destino com `null`. Um objeto `{}` é aceito.

Strings vazias não equivalem a omissão: nome vazio ou apenas com espaços é rejeitado, e `origin` vazio ou só com espaços é salvo como `null` (no PATCH, remove a origem). Nome e origem são salvos com `trim()` e validados até 120 caracteres antes dele.

Nos itinerários, nome é obrigatório na criação, não branco e limitado a 120 caracteres antes de `trim()`. Datas são obrigatórias na criação. A descrição é aparada; vazia ou só espaços vira `null`. No PATCH, descrição `null` preserva o valor, enquanto `""` o remove. `destinationId` opcional precisa existir em `destinations`: um UUID não nulo substitui o destino e `null` preserva o vínculo no PATCH, sem opção de desvincular neste contrato. O período inclusivo precisa estar dentro da viagem e, na edição, conter os dias já persistidos. Sobreposição entre paradas é permitida.

## Paginação

Aplicável à listagem de viagens, à listagem de itinerários, à prévia de exclusão e à listagem de lugares:

| Parâmetro | Tipo | Padrão | Regra |
| --- | --- | --- | --- |
| `page` | Inteiro de 32 bits | `0` | Índice da página, começando em zero; deve ser maior ou igual a zero. |
| `size` | Inteiro de 32 bits | `20` | Deve ser positivo; valores acima de `100` são aceitos e reduzidos para `100`. |

Os parâmetros são opcionais; valores vazios usam o padrão do controller. Valores não conversíveis para inteiro causam `400` pelo framework. O limite de 100 é aplicado ao tamanho efetivo, inclusive ao cálculo do deslocamento (`page × size efetivo`).

| Campo de resposta | Significado |
| --- | --- |
| `content` | Itens da página solicitada. |
| `page` | Índice solicitado. |
| `size` | Tamanho efetivo, já limitado a 100. |
| `totalElements` | Total de itens que atendem ao filtro, não apenas os da página. |
| `totalPages` | Quantidade de páginas; zero quando não há itens. |
| `last` | Indica que não há uma página posterior com resultados. |

Uma página além dos resultados retorna `200`, `content: []` e os totais, com `last: true`. Não há parâmetro de ordenação configurável. Cada rota descreve sua ordenação fixa. Chamadas de páginas diferentes não compartilham uma fotografia imutável dos dados.

## Erros compartilhados

Os erros tratados por `ApiExceptionHandler` e pela segurança usam o formato abaixo. Não existe campo estável `code` nesse contrato; `message` contém a mensagem literal atual em inglês.

```json
{
  "status": 401,
  "message": "Firebase Bearer token is required"
}
```

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Body ausente quando obrigatório, JSON ilegível ou violação das validações do DTO. |
| `400` | `Firebase token must contain a valid email` | Token sem e-mail válido (cadastro). |
| `401` | `Firebase Bearer token is required` | Header ausente, esquema incorreto ou token vazio. |
| `401` | `Invalid Firebase token` | Token inválido ou expirado. |
| `401` | `UID does not match the Firebase token` | `uuid` do corpo difere do UID do token (cadastro e login). |
| `403` | `User is suspended` | Perfil suspenso. |
| `403` | `You do not own this trip` | Viagem de outro proprietário; não se aplica à criação. |
| `403` | `Access denied` | Recusa pela camada Spring Security. |
| `404` | `User profile not found` | UID autenticado sem perfil local. |
| `404` | `Trip not found` | Viagem inexistente; não se aplica à criação. |
| `409` | `UID, email or username already registered` | Cadastro duplicado, inclusive por corrida concorrente nos índices únicos de `auth`/`users`. |
| `500` | `Database operation failed` | Violação de integridade capturada sem um tratamento de negócio específico. |
| `503` | `Database operation unavailable` | Falha de acesso ao banco capturada pelo handler. |
| `503` | `Firebase authentication unavailable` | Não foi possível validar o token por indisponibilidade da autenticação. |
| `503` | `External place source unavailable` | Falha na API externa de atrações (Foursquare) ou de cidades (Open-Meteo). |

Conflitos conhecidos de período retornam `409`. A edição de viagem preserva a resposta de negócio com `conflicts` quando o serviço identifica as paradas incompatíveis. Violações conhecidas dos triggers/constraints de período, inclusive em corridas concorrentes, retornam `{status, message}` sem `conflicts`: `Itinerary period must be inside the trip period`, `Remove itinerary days outside the new itinerary period first` ou `Adjust itineraries outside the new trip period first`, conforme a regra. Outras violações de integridade conservam o `500` documentado. Isso não adiciona detecção geral de edição concorrente.

As respostas `401` incluem `WWW-Authenticate: Bearer`. As páginas das operações acrescentam os erros específicos.

**Limite do formato:** UUID inválido no caminho e parâmetros não conversíveis geram `400`, mas não têm tratamento dedicado nesse handler. O corpo dessas respostas depende do Spring e não deve ser assumido como `{status, message}`. Outros erros gerados pelo framework, como método ou tipo de conteúdo incompatível, também não são padronizados pelo projeto. O OpenAPI deixa o corpo do `400` aberto para representar essa diferença. Não há mapeamento próprio de conflito de bloqueio otimista para `409`.

## Transações e repetição de chamadas

Cadastro, edição de perfil e criação, edição e exclusão de viagens e itinerários executam em transação: alterações no banco são confirmadas juntas ou revertidas em caso de falha. A prévia e a listagem de itinerários usam leitura com isolamento `REPEATABLE_READ` dentro de uma única chamada; as demais consultas usam transação somente de leitura, com o isolamento padrão.

Não há chave de idempotência, `ETag` ou `If-Match` implementado nos controllers. Repetir `POST /trips` ou `POST /trips/{id}/itineraries` cria outra viagem ou outro itinerário; repetir `POST /auth/register` retorna `409`. Repetir um DELETE após a exclusão retorna `404`. Repetir um PATCH com os mesmos valores é inofensivo e retorna `200`. Se uma resposta se perder, não presuma que a escrita falhou.

## Fontes da implementação

- [AuthController](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/AuthController.java), [UserController](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/UserController.java), [TripController](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java) e [ItineraryController](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java), com os serviços [AuthService](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java), [UserService](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/UserService.java), [TripService](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/TripService.java) e [ItineraryService](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java).
- [SecurityConfig](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/config/SecurityConfig.java) e [FirebaseAuthenticationFilter](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java).
- [ApiExceptionHandler](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java), [ErrorResponse](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ErrorResponse.java) e [SecurityErrors](../../trip.share/src/main/java/ufcg/software/engineering/trip/share/handlers/SecurityErrors.java).
