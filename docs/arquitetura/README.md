# Arquitetura do TripShare — Backend

Este documento descreve a arquitetura do TripShare. A seção 1 (visão geral) é igual nos repositórios `TripShare-Frontend` e `TripShare-Backend`. A seção 2 detalha a arquitetura do backend.

<!-- INÍCIO: visão geral compartilhada. Este bloco é idêntico em TripShare-Frontend/docs/arquitetura/README.md e TripShare-Backend/docs/arquitetura/README.md. Ao alterar um, copie o bloco para o outro. -->

## 1. Visão geral

O TripShare é uma plataforma para planejar viagens por período: o viajante cria uma viagem, escolhe destinos, descobre atrações, guarda o que quer visitar num carrinho e monta o roteiro de cada dia, de forma manual ou automática. O escopo vigente é o do Plano B, com os requisitos `RF-01`–`RF-05` e `RF-08`–`RF-17`.

O sistema tem três camadas, mantidas em dois repositórios:

| Camada | Repositório | Tecnologias principais | Responsabilidade |
| --- | --- | --- | --- |
| Frontend | `TripShare-Frontend` | React 19, TypeScript, Vite, React Router, TanStack Query, SDK do Firebase | Interface web, cadastro e login no Firebase, chamadas à API e visualização do roteiro (lista, timeline e mapa). |
| Backend | `TripShare-Backend` | Java 17, Spring Boot 4.1 (Web MVC, Security, Data JPA, Validation), Firebase Admin SDK | API REST em JSON, validação do token, regras de negócio, geração de roteiros e integração com as fontes externas de lugares e destinos. |
| Banco de dados | `TripShare-Backend` | PostgreSQL 16, Flyway | Usuários, viagens, paradas, dias, atividades, carrinho, destinos e locais. O esquema é versionado pelas migrations do Flyway. |

```mermaid
flowchart LR
    user(["Viajante<br/>navegador"])

    subgraph FE["TripShare-Frontend"]
        spa["SPA React + TypeScript"]
        proxy["Nginx ou Vite<br/>proxy /api"]
    end

    subgraph BE["TripShare-Backend · Spring Boot"]
        filter["FirebaseAuthenticationFilter"]
        ctrl["Controllers"]
        svc["Services"]
        repo["Repositories · JPA"]
    end

    db[("PostgreSQL 16")]

    subgraph EXT["Serviços externos"]
        fb["Firebase Authentication"]
        fsq["Foursquare Places"]
        om["Open-Meteo Geocoding"]
        osm["OpenStreetMap tiles"]
    end

    user --> spa
    spa -- "cadastro e login · ID token" --> fb
    spa -- "HTTPS · REST JSON<br/>Authorization: Bearer" --> proxy
    proxy -- "remove /api" --> filter
    filter -- "verifica o token" --> fb
    filter --> ctrl --> svc --> repo -- "SQL" --> db
    svc -- "busca e detalhes de locais" --> fsq
    svc -- "busca de cidades" --> om
    spa -- "imagens do mapa" --> osm
```

*Figura 1 – Visão geral da arquitetura do TripShare.*

### 1.1 Comunicação entre frontend e backend

- O frontend chama a API em `/api`, na mesma origem da página. Em desenvolvimento, o Vite encaminha `/api` para `http://localhost:8080`. No container, o Nginx faz o mesmo. Os dois proxies removem o prefixo `/api`, porque o backend publica as rotas sem prefixo (`/trips`, `/auth/login` etc.). Por isso o backend não precisa de CORS.
- A API é REST, com corpo em JSON. Datas usam `YYYY-MM-DD` e instantes usam ISO 8601. Os erros têm o formato `{ status, message }`. O contrato está em `TripShare-Backend/docs/openapi.yaml`, e o frontend guarda um espelho somente-leitura em `TripShare-Frontend/docs/openapi.yaml`.
- Em ambiente publicado, o tráfego deve usar HTTPS, porque o ID token viaja no cabeçalho `Authorization`.

### 1.2 Autenticação

O cadastro e o login acontecem no frontend, pelo SDK do Firebase Authentication (e-mail e senha ou Google). O Firebase devolve um **ID token** (JWT assinado) e o UID do usuário. O backend não guarda senhas e não cria sessão: ele é **stateless**. Cada requisição envia `Authorization: Bearer <ID token>`, e o `FirebaseAuthenticationFilter` valida esse token com o Firebase Admin SDK antes de a requisição chegar ao controller. O frontend mantém o login com a persistência local do SDK e renova o token com `getIdToken()`. O perfil do TripShare (nome, username, situação da conta e aceite dos termos) fica no PostgreSQL, ligado ao UID do Firebase.

```mermaid
sequenceDiagram
    autonumber
    actor U as Viajante
    participant FE as Frontend
    participant FB as Firebase Auth
    participant BE as Backend
    participant DB as PostgreSQL

    U->>FE: e-mail e senha ou Google
    FE->>FB: signIn / createUser
    FB-->>FE: UID + ID token
    alt primeiro acesso
        FE->>BE: POST /auth/register · Bearer + perfil + versões dos termos
        BE->>FB: verifyIdToken
        BE->>DB: grava auth, users e terms_acceptances
        BE-->>FE: 201 · perfil
    else conta existente
        FE->>BE: POST /auth/login · Bearer + { uuid }
        BE->>FB: verifyIdToken
        BE->>DB: busca o perfil pelo UID
        BE-->>FE: 200 perfil · 404 sem perfil · 403 suspenso
    end
    Note over FE: só agora a sessão fica "authenticated"
    FE->>BE: GET /trips · Bearer (em toda requisição)
    BE->>FB: verifyIdToken
    BE-->>FE: 200 · viagens do usuário
```

*Figura 2 – Sequência de cadastro, login e primeira requisição autenticada.*

### 1.3 Serviços externos

| Serviço | Quem chama | Uso | Observações |
| --- | --- | --- | --- |
| Firebase Authentication | Frontend (SDK web) e backend (Admin SDK) | Contas, login com e-mail/senha e Google, emissão e verificação do ID token. | O TripShare não guarda senhas. O frontend e o backend precisam usar o mesmo projeto Firebase. |
| Foursquare Places | Backend (`ExternalPlaceClient`) | Feed Explorar (RF-09), detalhes de locais externos (RF-08) e inclusão de atrações no carrinho (RF-10). | A chave (Service API Key) fica só no backend, em `.secrets/foursquare.txt`. |
| Open-Meteo Geocoding | Backend (`DestinationClient`) | Busca de cidades e destinos da viagem (RF-04). | Não exige chave. O uso gratuito é restrito a fins não comerciais e exige atribuição (CC BY 4.0), exibida no frontend. O frontend nunca chama o provedor diretamente. |
| OpenStreetMap | Frontend (navegador) | Imagens do mapa do roteiro (RF-17) e mapa embutido nos detalhes do local. | Não exige chave. A atribuição é exibida no mapa. |

Sem a chave do Foursquare, o backend sobe normalmente, mas o Feed Explorar e a inclusão de atrações externas respondem `503`. Sem a credencial do Firebase, o backend não inicia.

### 1.4 Decisões arquiteturais

| Decisão | Motivo |
| --- | --- |
| SPA separada da API, em repositórios distintos | Frontend e backend evoluem e são publicados de forma independente. O contrato OpenAPI é o ponto de acordo entre os dois. |
| Backend em camadas (controller → service → repository) | Separa HTTP, regra de negócio e persistência. Os serviços podem ser testados sem HTTP e sem banco real. |
| API stateless com Bearer token | Sem sessão no servidor, qualquer instância atende qualquer requisição. Como não há cookie, não há risco de CSRF, e o token não fica guardado manualmente em `localStorage`. |
| PostgreSQL relacional | Usuários, viagens, dias, atividades e carrinho têm relacionamentos e restrições bem definidos (chaves estrangeiras, triggers de período), que o banco garante por conta própria. |
| Flyway para o esquema e Hibernate só em `validate` | O esquema muda apenas por migrations versionadas e revisáveis. O Hibernate não altera tabelas. |
| Integrações externas atrás de clientes no backend | Protege as chaves, permite cache e timeout em um só lugar e troca falhas externas por `503` controlado. |
| Concorrência otimista no roteiro (`revision`) e confirmação de avisos (`confirmation`) | Evita que duas abas sobrescrevam o mesmo roteiro e obriga o viajante a aceitar avisos (sobreposição, local repetido, fora da janela do dia). |

### 1.5 Execução e entrega

| Ambiente | Frontend | Backend e banco |
| --- | --- | --- |
| Desenvolvimento | `npm run dev` (Vite em `:5173`, proxy `/api` → `:8080`) | `./mvnw spring-boot:run`, com o Spring iniciando o PostgreSQL pelo Docker Compose |
| Containers | Imagem Node 22 (build) + Nginx (`:3000` → `:80`) | `docker compose --profile app up`: `postgres` → `migrate` (Flyway) → `spring` (`:8080`) |
| CI (GitHub Actions) | `npm ci`, lint, testes, build e build da imagem Docker; CodeQL | Build do JAR, build da imagem e validação das migrations em PostgreSQL real (Testcontainers) |

<!-- FIM: visão geral compartilhada -->

## 2. Arquitetura do backend

O backend é uma API REST em Spring Boot 4.1.1 com Java 17, construída com Maven. O código fica em `trip.share/` e segue a **Arquitetura em Camadas**: controllers recebem o HTTP, services concentram as regras de negócio e repositories acessam o PostgreSQL. A segurança é um filtro que roda antes de tudo isso. Os clientes HTTP dos provedores externos ficam na camada de serviço.

| Preocupação | Tecnologia |
| --- | --- |
| Framework web | Spring Boot 4.1.1, `spring-boot-starter-webmvc` |
| Segurança | Spring Security + Firebase Admin SDK 9.11 |
| Validação de entrada | Bean Validation (`spring-boot-starter-validation`) |
| Persistência | Spring Data JPA (Hibernate) + driver PostgreSQL |
| Esquema do banco | Flyway 12 (`flyway-database-postgresql`) |
| JSON | Jackson 3 (`tools.jackson`) |
| Redução de código repetido | Lombok |
| HTTP para provedores externos | `java.net.http.HttpClient` |
| Testes | JUnit 5, Spring Boot Test, MockMvc, Spring Security Test, H2, Testcontainers (PostgreSQL) |
| Entrega | Dockerfile multi-stage (JDK 17 → JRE 17), Docker Compose |

### 2.1 Camadas

```mermaid
flowchart TB
    http(["Requisição HTTP<br/>Authorization: Bearer"])

    subgraph SEC["Segurança · handlers/ e config/"]
        filter["FirebaseAuthenticationFilter"]
        token["FirebaseTokenService"]
    end

    subgraph WEB["Apresentação · controller/ e dto/"]
        ctrl["Controllers REST<br/>@Valid DTOs de entrada e saída"]
        advice["ApiExceptionHandler<br/>exceções → status + JSON"]
    end

    subgraph BIZ["Negócio · service/"]
        svc["Services<br/>@Transactional"]
        planner["SmartItineraryPlanner<br/>algoritmo puro"]
        clients["ExternalPlaceClient<br/>DestinationClient"]
    end

    subgraph PER["Persistência · repository/ e models/"]
        repo["Repositories Spring Data JPA"]
        ent["Entidades JPA"]
    end

    db[("PostgreSQL 16")]
    fb[["Firebase Auth"]]
    fsq[["Foursquare Places"]]
    om[["Open-Meteo"]]

    http --> filter
    filter --> token --> fb
    filter -- "AuthenticatedUser no SecurityContext" --> ctrl
    ctrl --> svc
    svc --> planner
    svc --> clients
    clients --> fsq
    clients --> om
    svc --> repo --> ent
    repo -- "SQL" --> db
    svc -. "lança exceções de domínio" .-> advice
```

*Figura 3 – Camadas do backend.*

| Pacote (`ufcg.software.engineering.trip.share`) | Responsabilidade |
| --- | --- |
| `Application` | Ponto de entrada (`@SpringBootApplication`). |
| `config/` | `SecurityConfig` (cadeia de filtros), `FirebaseConfig`/`FirebaseProperties` (Admin SDK), `LegalConfig`/`LegalProperties` (versões dos termos exigidas), `PlanningConfig`/`PlanningProperties` (velocidade média para estimar deslocamentos). |
| `handlers/` | `FirebaseAuthenticationFilter` (lê e valida o Bearer) e `SecurityErrors` (respostas JSON `401`/`403`/`503` da segurança). |
| `controller/` | Um controller por recurso. Só traduz HTTP: lê path, query e body (`@Valid`), pega `@AuthenticationPrincipal AuthenticatedUser` e chama o serviço. Não tem regra de negócio. |
| `dto/` | Records de entrada (`*Request`) e saída (`*Response`). As entidades JPA nunca saem pela API. |
| `service/` | Regras de negócio, transações, autorização por dono, geração de roteiros e clientes externos. |
| `service/utils/` | `SearchCache` (cache em memória), `ItineraryTiming` (cálculos de horário), `PlanningConfirmation` (token de confirmação) e `FoursquareCategoryMapping` (interesses → categorias). |
| `repository/` | Interfaces Spring Data JPA, com consultas derivadas e `@Query` quando precisa. `TripRepository.findForUpdate` usa `PESSIMISTIC_WRITE`. |
| `models/` | Entidades JPA e enums (`UserRole`, `UserStatus`, `PlaceType`, `TimeConstraintType`). |
| `exceptions/` | Exceções de domínio com um `reason` (enum) e o `ApiExceptionHandler` (`@RestControllerAdvice`), que converte cada motivo em status HTTP. |
| `resources/db/migration/` | Migrations Flyway `V1`–`V5`. |

### 2.2 Controllers e rotas

Todas as rotas exigem `Authorization: Bearer <ID token>`. Não há rota pública. A lista completa, com exemplos e erros, está em [api/README.md](../api/README.md).

| Controller | Base | Operações | Serviço | RFs |
| --- | --- | --- | --- | --- |
| `AuthController` | `/auth` | `POST /register`, `POST /login` | `AuthService` | RF-01, RF-02 |
| `UserController` | `/users` | `GET /{id}`, `PATCH /me` | `UserService` | RF-03 |
| `DestinationController` | `/destinations` | `GET` (busca), `POST` (salvar ou manual) | `DestinationService` | RF-04 |
| `TripController` | `/trips` | `GET`, `GET /{id}`, `POST`, `PATCH /{id}`, `GET /{id}/delete-preview`, `DELETE /{id}`, `GET /{id}/places` | `TripService` | RF-04, RF-05, RF-08 |
| `ItineraryController` | `/trips/{id}/itineraries` | CRUD de paradas | `ItineraryService` | RF-04, RF-05 |
| `ExploreController` | `/trips/{id}/explore` | `GET` | `ExploreService` | RF-09 |
| `TripCartController` | `/trips/{id}/cart-items` | `GET`, `POST`, `PATCH /{itemId}`, `DELETE /{itemId}`, `PUT /{itemId}/time-constraint` | `TripCartService` | RF-10, RF-11, RF-12 |
| `PlaceController` | `/places` | `GET /{placeId}`, `GET /external/{source}/{externalId}` | `PlaceDetailService` | RF-08 |
| `DailyItineraryController` | `/trips/{id}/days` | `GET`, `GET /{dayId}`, `PUT`, `DELETE /{dayId}/activities` | `DailyItineraryService` | RF-14, RF-15, RF-16, RF-17 |
| `SmartItineraryController` | `/trips/{id}` | `POST /generate`, `POST /days/{dayId}/generate` | `SmartItineraryService` | RF-13 |

### 2.3 Caminho de uma requisição

```mermaid
sequenceDiagram
    autonumber
    participant C as Frontend
    participant F as FirebaseAuthenticationFilter
    participant T as FirebaseTokenService
    participant Ctl as TripCartController
    participant S as TripCartService
    participant TS as TripService
    participant X as ExternalPlaceClient
    participant R as Repositories
    participant DB as PostgreSQL
    participant H as ApiExceptionHandler

    C->>F: POST /trips/{id}/cart-items · Bearer
    F->>T: validate(token)
    T-->>F: AuthenticatedUser(uid, email)
    F->>Ctl: SecurityContext preenchido
    Ctl->>Ctl: @Valid AddCartItemRequest
    Ctl->>S: add(tripId, request, identity)
    S->>TS: ownedTripForUpdate(tripId, identity)
    TS->>R: perfil ativo + viagem do dono (SELECT ... FOR UPDATE)
    R->>DB: SQL
    S->>X: findByExternalId (cache de 15 min)
    S->>R: grava place, cart_item ou activity
    R->>DB: INSERT
    S-->>Ctl: CartItemAdditionResponse
    Ctl-->>C: 201 JSON
    Note over S,H: Em qualquer etapa, uma exceção de domínio<br/>vira status + { status, message } no ApiExceptionHandler
```

*Figura 4 – Caminho de uma requisição autenticada no backend.*

1. **Filtro:** `FirebaseAuthenticationFilter` (`OncePerRequestFilter`) exige o prefixo `Bearer`. Sem token, ou com token inválido, responde `401`. Se o Firebase estiver fora do ar, responde `503`. Com token válido, coloca `AuthenticatedUser(uid, email)` no `SecurityContext`.
2. **Controller:** converte path e query, valida o body com `@Valid` (`400` se inválido) e repassa a identidade ao serviço.
3. **Service:** abre a transação e verifica, nesta ordem: perfil existe (`404`), perfil ativo (`403`), viagem existe e pertence ao usuário (`404`). Não há exceção para administradores.
4. **Repository e banco:** consultas JPA. As triggers e constraints do banco são a última linha de defesa (por exemplo, o período das paradas dentro do período da viagem).
5. **Erros:** cada serviço lança uma exceção de domínio com um `reason`. O `ApiExceptionHandler` faz um `switch` exaustivo sobre o motivo e devolve o status (`400`, `404`, `409`, `503` etc.) com `{ status, message }`. Conflitos com avisos devolvem também `revision`, `confirmation` e `warnings`.

### 2.4 Serviços e regras de negócio

| Serviço | Responsabilidade |
| --- | --- |
| `AuthService` | Login e cadastro. Confere se o `uuid` do corpo é igual ao UID do token, exige e-mail válido no token e as versões atuais dos termos, e grava `auth`, `users` e `terms_acceptances` numa só transação. Usa `409` para UID, e-mail ou username repetidos. |
| `FirebaseTokenService` | Chama `FirebaseAuth.verifyIdToken` e devolve `AuthenticatedUser`. |
| `UserService` | Perfil público (sem e-mail) e edição do próprio perfil. |
| `TripService` | CRUD da viagem, paginação (máx. 100), prévia e exclusão com confirmação, bloqueio de mudanças de período que deixariam paradas ou dias de fora. Também oferece `ownedTrip` e `ownedTripForUpdate`, usados pelos outros serviços para autorizar. |
| `ItineraryService` | Paradas da viagem, com período dentro do da viagem e destino opcional. |
| `DestinationService` | Busca destinos primeiro no banco e depois no Open-Meteo, com `SearchCache` (1.000 buscas, 6 h). Salva o destino escolhido ou um destino manual. |
| `ExploreService` | Feed Explorar: escolhe o destino (da viagem ou da parada), traduz interesses em categorias do Foursquare, busca atrações e marca as que já estão na viagem. |
| `PlaceDetailService` | Detalhes de um local do catálogo ou de um local externo, pela referência `source`/`externalId`. |
| `TripCartService` | Carrinho global e do dia: inclusão (importa o local externo para `places`), edição, remoção e restrição de horário. Calcula avisos (`DUPLICATE_PLACE`, `OVERLAP`, `OUTSIDE_DAY_WINDOW`) e exige `confirmation` para gravar com eles. |
| `DailyItineraryService` | Lê e salva o roteiro de vários dias de uma vez (`PUT /trips/{id}/days`). Move itens entre carrinho e atividades, valida janelas e controla a `revision`. |
| `SmartItineraryService` | Geração automática para um dia ou para a viagem inteira: reúne candidatos do carrinho e delega ao `SmartItineraryPlanner`. |
| `SmartItineraryPlanner` | Algoritmo puro, sem Spring e sem banco. Encaixa primeiro os horários fixos (`FIXED_START`), depois as janelas (`WINDOW`, por fim mais cedo) e por último o restante. Estima deslocamentos pela distância de Haversine e uma velocidade média (padrão 30 km/h). Devolve o que foi agendado e o que sobrou. |
| `ExternalPlaceClient` | Cliente do Foursquare Places (`/places/search` e detalhes), com timeout configurável. Cache de detalhes (1.024 entradas, 15 min) e cache de buscas. Uma chave ausente ou erro do provedor vira `503`. |
| `DestinationClient` | Cliente do Open-Meteo Geocoding, sem chave. Aceita cidades, ilhas, estados e municípios e descarta bairros. |

### 2.5 Transações e concorrência

- Cada método público de serviço define sua transação (`@Transactional`). As leituras usam `readOnly = true`, e as que montam várias consultas usam `REPEATABLE_READ`. `spring.jpa.open-in-view=false`: nenhuma consulta ocorre fora do serviço.
- **Bloqueio pessimista:** escritas sobre uma viagem carregam a linha com `SELECT ... FOR UPDATE` (`ownedTripForUpdate`). Duas edições simultâneas da mesma viagem são, portanto, feitas uma de cada vez.
- **Concorrência otimista do roteiro:** `trips.itinerary_revision` aumenta a cada gravação do roteiro. O cliente envia a `revision` lida. Se ela estiver desatualizada, a API recusa e o cliente recarrega.
- **Confirmação de avisos:** quando uma inclusão ou gravação gera avisos, a API responde `409` com um `confirmation`, que é um hash SHA-256 do conteúdo (`PlanningConfirmation`). O cliente reenvia o mesmo corpo com esse valor, e a API recalcula os avisos antes de gravar.
- **Cadastro entre Firebase e PostgreSQL:** não existe transação distribuída. O backend grava o perfil de forma atômica no PostgreSQL. A compensação (excluir a conta no Firebase se o perfil falhar) fica a cargo do frontend.

### 2.6 Persistência

O modelo e as decisões estão em [database.md](../database.md) e [database-dictionary.md](../database-dictionary.md). Resumo:

```mermaid
erDiagram
    auth ||--|| users : "identidade"
    users ||--o{ terms_acceptances : "aceita"
    users ||--o{ trips : "é dono"
    countries ||--o{ destinations : "país"
    destinations |o--o{ trips : "destino fixo (opcional)"
    destinations |o--o{ itineraries : "destino da parada"
    destinations |o--o{ places : "importado de"
    trips ||--o{ itineraries : "paradas"
    trips ||--o{ itinerary_days : "dias"
    trips ||--o{ cart_items : "carrinho"
    trips }o--o{ interests : "trip_interests"
    itinerary_days ||--o{ activities : "agenda"
    itinerary_days |o--o{ cart_items : "carrinho do dia"
    places |o--o{ activities : "visita"
    places ||--o{ cart_items : "item"
    places ||--o{ place_opening_hours : "horários"
```

*Figura 5 – Entidades principais.*

- O planejamento segue `trips → itinerary_days → activities`. Itens ainda sem horário ficam em `cart_items`: sem dia, é o carrinho global; com dia, é o carrinho daquele dia.
- `destinations` (cidades) e `places` (atrações) são tabelas separadas, e as FKs impedem misturar os dois.
- O Flyway é o único responsável pelo esquema (`V1`–`V5`). O Hibernate roda em `ddl-auto=validate` e para a aplicação se as entidades não baterem com as tabelas. `clean` e baseline automática estão desligados, e migrations já aplicadas nunca são editadas.
- Os UUIDs internos são gerados pelo JPA. O UID do Firebase é uma string separada, em `auth.uuid`.

### 2.7 Configuração e segredos

| Propriedade | Variável | Padrão |
| --- | --- | --- |
| `app.firebase.key-path` | `FIREBASE_KEY_PATH` | `file:../.secrets/firebase.json` (obrigatório para iniciar) |
| `app.foursquare.key-path` | `FOURSQUARE_KEY_PATH` | `file:../.secrets/foursquare.txt` (opcional; sem ele, `503` no Explorar) |
| `app.foursquare.timeout-seconds` | `FOURSQUARE_TIMEOUT_SECONDS` | `5` |
| `app.destinations.timeout-seconds` | `DESTINATIONS_TIMEOUT_SECONDS` | `5` |
| `app.legal.terms-of-use-version` / `privacy-policy-version` | `APP_LEGAL_*` | `1.0` (iguais às fixadas no frontend) |
| `app.planning.average-speed-kmh` | `APP_PLANNING_AVERAGE_SPEED_KMH` | `30` |
| `spring.datasource.*` | `SPRING_DATASOURCE_*` | Fornecido pelo Docker Compose |

Os segredos ficam em `.secrets/`, fora do Git, e são montados como somente leitura no container (`/run/secrets/`). As propriedades usam `@ConfigurationProperties` com `@Validated`: um valor inválido impede a aplicação de subir.

### 2.8 Implantação

```mermaid
flowchart LR
    subgraph compose["docker compose --profile app"]
        pg[("postgres:16<br/>:5432 · volume pgdata")]
        mig["migrate<br/>Flyway via Maven"]
        app["spring<br/>eclipse-temurin:17-jre<br/>:8080"]
    end
    secrets[/".secrets/<br/>firebase.json · foursquare.txt"/]
    fe(["Frontend · proxy /api"])

    pg -- "healthy" --> mig
    mig -- "concluído" --> app
    secrets -- "bind somente leitura" --> app
    fe --> app --> pg
```

*Figura 6 – Serviços do Docker Compose.*

- O **Dockerfile** tem três estágios: `build` (JDK 17, `mvnw clean verify`, que roda os testes), `migrate` (reaproveita o build para rodar `flyway:migrate` offline) e `runtime` (JRE 17 com só o JAR).
- Em desenvolvimento, `./mvnw spring-boot:run` usa o `spring-boot-docker-compose` para subir só o PostgreSQL e configurar a conexão. O script `scripts/database.sh` cuida de iniciar, migrar e carregar os dados de demonstração.

### 2.9 Qualidade e testes

| Tipo | Exemplos | Banco |
| --- | --- | --- |
| Unidade de serviço e algoritmo | `SmartItineraryPlannerTest`, `TripCartServiceTest`, `SearchCacheTest`, `ExternalPlaceClientTest` | — (dependências simuladas) |
| API com MockMvc | `TripApiTest`, `AuthApiTest`, `ExploreApiTest`, `FirebaseSecurityMockMvcTest` | H2 ou simulado, perfil `test` |
| Integração com PostgreSQL | `*PostgresIT`, `DatabaseMigrationIT` | PostgreSQL 16 real via Testcontainers (`./mvnw verify -Pdatabase-it`) |

O CI (GitHub Actions) gera o JAR, constrói a imagem `runtime` e valida as migrations e a integridade num PostgreSQL real.

### 2.10 Documentos relacionados

| Documento | Conteúdo |
| --- | --- |
| [README.md](../README.md) | Índice de toda a documentação do backend. |
| [auth.md](../auth.md) | Fluxo de autenticação no código, classe por classe. |
| [api/README.md](../api/README.md) e [api/conventions.md](../api/conventions.md) | Referência e convenções das rotas. |
| [openapi.yaml](../openapi.yaml) | Contrato da API. |
| [database.md](../database.md) e [database-dictionary.md](../database-dictionary.md) | Modelo, migrations e dicionário de dados. |
| [especificacao-do-projeto.md](../especificacao-do-projeto.md) | Requisitos funcionais e situação de cada um no backend. |
