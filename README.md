# TripShare-Backend

Backend do sistema TripShare, desenvolvido durante a disciplina de Engenharia de Software.

O projeto é uma aplicação **Spring Boot 4.1.1** (Java 17) construída com **Maven**, com persistência em
**PostgreSQL**. Todo o código-fonte fica no diretório [`trip.share/`](./trip.share).

## Pré-requisitos

- Java 17+
- Maven Wrapper `./mvnw`, já incluído no projeto (Maven 3.10.0)
- Docker e Docker Compose em execução (para PostgreSQL local ou execução completa em containers)

## Como executar

### Localmente

Coloque o JSON da conta de serviço do Firebase em `.secrets/firebase.json` e a Service API Key da API de locais do Foursquare (texto puro) em `.secrets/foursquare.txt`, na raiz do repositório.
O caminho local padrão considera a execução dentro de `trip.share/`:

```bash
cd trip.share
./mvnw spring-boot:run \
  -Dspring-boot.run.arguments="--spring.docker.compose.file=../docker-compose.yaml"
```

O `spring-boot-docker-compose` inicia somente PostgreSQL e configura a conexão da aplicação local
automaticamente. O serviço `spring` pertence ao perfil Compose `app`, que fica desativado nesse fluxo,
evitando duas aplicações na porta 8080. Não ative esse perfil ao executar a aplicação localmente.

### Com Docker

```bash
# Na raiz do repositório:
docker compose --profile app up --build
```

A credencial do Firebase é o JSON de uma conta de serviço do projeto usado pelo frontend; a do Foursquare é a Service API Key salva em `.secrets/foursquare.txt` (`FOURSQUARE_KEY_PATH`).
Os arquivos em `.secrets/` são somente para leitura e nunca devem ser versionados. A aplicação exige a credencial do Firebase para iniciar e a do Foursquare ao consultar locais externos; os comandos de banco e
os testes comuns não precisam delas. `FIREBASE_KEY_PATH` configura a
JVM local; `FIREBASE_CREDENTIALS_FILE` configura o caminho no host para Docker. Ambas são opcionais
quando o arquivo está em `.secrets/firebase.json` na raiz: localmente é usado o caminho padrão,
e o Compose monta o arquivo em `/run/secrets/firebase.json` e informa esse caminho automaticamente.

Sobem o banco, o migrador e a aplicação; o migrador termina antes de a aplicação iniciar:

| Serviço    | Descrição                                                                | Porta  |
|------------|--------------------------------------------------------------------------|--------|
| `spring`   | API (build a partir do `Dockerfile` do projeto)                          | `8080` |
| `postgres` | PostgreSQL 16, banco `mydatabase` (user/senha `postgres`), volume `pgdata` | `5432` |
| `migrate`  | Flyway valida o histórico e aplica migrations pendentes                 | —      |

Para encerrar:

```bash
docker compose --profile app down
```

A API sobe em `http://localhost:8080`.

## Build e testes

```bash
cd trip.share
./mvnw clean verify
```

O Dockerfile usa o mesmo Maven Wrapper e executa os testes antes de gerar a imagem final com Java 17.
No Windows, substitua `./mvnw` por `mvnw.cmd`.

A persistência usa Spring Data JPA com PostgreSQL. O teste de inicialização ativa o perfil Spring `test`,
com H2 em memória e integração automática com Compose desabilitada. Ele verifica a conexão e a
inicialização do JPA sem depender de Docker; não substitui testes de integração com PostgreSQL.
H2 tem escopo `test` e não é incluído no JAR da aplicação.

Para validar o esquema e migrations em PostgreSQL 16 real (Docker obrigatório):

```bash
./mvnw verify -Pdatabase-it
```

## Continuous Integration

The [Backend CI workflow](.github/workflows/ci.yml) runs on every push, every pull request,
and manual dispatch. It uses Ubuntu 24.04, Eclipse Temurin Java 17, the project's Maven Wrapper,
and Maven dependency caching. Each job has a 30-minute timeout.

| Check | Validation | Artifact |
| --- | --- | --- |
| **Build** | Compiles and packages the executable JAR, then builds the Dockerfile's `runtime` image. The Dockerfile also runs its existing tests. | `backend-jar` |
| **Database Validation** | Runs `DatabaseMigrationIT` against disposable PostgreSQL 16 containers, covering the migration, checksums, rollback, seeds, constraints, period triggers, and cascades. | `database-validation-reports` |
| **Full Test Suite** | Runs all Surefire tests and all Failsafe integration tests through the `database-it` profile, including the database migration suite. | `full-test-reports` |

The checks run independently. A failed command fails its check; missing Docker is an error,
not a reason to skip integration tests. Database tests intentionally run in both their dedicated
check and the full suite. No Firebase or Foursquare credentials are required: tests use mocks,
local fixtures, and disposable databases.

Test reports are uploaded even when tests fail, provided Maven created them. Artifacts are
available on the workflow run page for 14 days. The JAR is uploaded after packaging, so it may
be available even if the subsequent Docker build fails; its presence alone does not indicate
that all checks passed. The Docker image is built locally on the runner and is not published.

New runs cancel outdated runs for the same event and Git reference. Push and pull-request
runs remain separate, so pushing to a branch with an open PR can trigger both.

To reproduce the checks locally, use Java 17 and start Docker. Run the Maven commands from
`trip.share/`, one at a time because they share the `target/` directory:

```bash
# Build the executable JAR.
./mvnw -B -ntp clean package -DskipTests

# Validate database migrations and integrity.
./mvnw -B -ntp -Pdatabase-it -Dit.test=DatabaseMigrationIT \
  clean test-compile failsafe:integration-test failsafe:verify

# Run all tests, including PostgreSQL integration tests.
./mvnw -B -ntp clean verify -Pdatabase-it -DfailIfNoTests=true
```

Run the Docker build from the repository root:

```bash
docker build --target runtime --tag tripshare-backend:ci .
```

Validate workflow changes with `actionlint` from the repository root. The workflow reports
check results; repository branch-protection settings determine whether they are required to merge.

## Banco de dados e migrations

Dentro de `trip.share/`, use:

```bash
./scripts/database.sh start          # inicia e atualiza somente o banco
./scripts/database.sh status         # mostra versões aplicadas e pendentes
./scripts/database.sh restart        # reinicia e verifica migrations novamente
./scripts/database.sh migrate        # aplica novas versões sem reiniciar
./scripts/database.sh start --demo   # inclui dados fictícios, apenas em desenvolvimento
```

Flyway é o responsável pelo esquema; Hibernate apenas valida. Os scripts preservam o volume e
recusam baseline automática em banco não vazio sem histórico. Reiniciar diretamente pelo Docker
Desktop não substitui os comandos acima. Variáveis e credenciais de desenvolvimento estão em
`trip.share/.env.example`; copie para `.env` na raiz do repositório quando necessário.

**O esquema foi remodelado em uma única migration (`V1__create_schema.sql`).** Bancos locais criados
com as antigas V1–V8 falham na validação do Flyway e precisam ser recriados. Isso apaga os dados locais;
se quiser guardá-los, faça um dump antes (na raiz do repositório, com o PostgreSQL iniciado):

```bash
mkdir -p .old
docker compose exec -T postgres sh -c 'exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB"' > .old/before_remodel.sql
docker compose --profile tools down -v
cd trip.share && ./scripts/database.sh start
```

Os seeds usam UIDs fictícios e não habilitam login real.

Consulte a [modelagem e o diagrama](docs/database.md) e o [dicionário de dados](docs/database-dictionary.md).
O planejamento segue `trips → itineraries → itinerary_days → activities`, com `places` como catálogo de locais.

## Estrutura do projeto

```
.
├── README.md               # documentação geral do repositório
├── .gitignore
├── Dockerfile              # build, migrador Flyway e runtime Java 17
├── docker-compose.yaml     # postgres, migrate e spring
├── .dockerignore
└── trip.share/             # projeto Spring Boot (Maven)
    ├── pom.xml             # dependências e build (Spring Boot 4.1.1, Java 17)
    ├── mvnw / mvnw.cmd     # Maven Wrapper
    ├── .mvn/wrapper/       # configuração do wrapper
    ├── src/main/java/ufcg/software/engineering/trip/share/
    │   ├── Application.java    # ponto de entrada (@SpringBootApplication)
    │   └── config/, controller/, dto/, handlers/, models/, repository/, service/
    ├── src/main/resources/
    │   ├── application.properties
    │   ├── static/             # recursos estáticos
    │   └── templates/          # templates de view
    ├── src/test/java/ufcg/software/engineering/trip/share/
    │   └── ApplicationTests.java
    └── HELP.md             # referência gerada pelo Spring Initializr
```

## API

A referência completa das rotas de viagens está em [docs/api/README.md](docs/api/README.md),
com [convenções compartilhadas](docs/api/conventions.md), uma página por operação e
o [contrato OpenAPI](docs/openapi.yaml). Consulte essas páginas antes de integrar ou alterar as rotas.

O frontend cadastra/autentica a conta no Firebase e obtém o **ID token**. A API local responde em
`http://localhost:8080`; em ambiente publicado, envie os tokens por HTTPS. O UID Firebase é uma string
opaca, armazenada em `auth.uuid`; os IDs internos de `auth` e `users` são UUIDs distintos.

Todos os endpoints exigem `Authorization: Bearer <firebase-id-token>`. O backend verifica o token.
No cadastro e no login, também exige igualdade exata entre o UID verificado e `uuid` no corpo. Não há
senha nem emissão de token no backend.

### Endpoints disponíveis

| Método | Caminho | Autenticação | Descrição |
|--------|---------|--------------|-----------|
| `POST` | `/auth/register` | Firebase ID token | Cria o perfil local associado à conta Firebase. Retorna `201`. |
| `POST` | `/auth/login` | Firebase ID token | Busca o perfil existente associado ao UID Firebase. Retorna `200`. |
| `GET` | `/users/{id}` | Firebase ID token | Retorna informações públicas do perfil identificado por `id`. |
| `PATCH` | `/users/me` | Firebase ID token | Atualiza campos do perfil do usuário autenticado. |
| `POST` | `/trips` | Firebase ID token | Cria uma viagem vinculada ao usuário autenticado. Retorna `201`. |
| `PATCH` | `/trips/{id}` | Firebase ID token | Atualiza nome, origem ou período da viagem do usuário autenticado. Retorna `200`. |
| `GET` | `/trips/{id}/delete-preview` | Firebase ID token | Lista os itinerários que a exclusão removerá. |
| `DELETE` | `/trips/{id}?confirm=true` | Firebase ID token | Exclui a viagem e seu planejamento. Retorna `204`. |
| `GET` | `/trips/{id}/places` | Firebase ID token | Lista os lugares do catálogo usados pela viagem. |

### Cadastro de perfil

`POST /auth/register`, após a criação da conta no Firebase:

```json
{
  "uuid": "uid-retornado-pelo-firebase",
  "username": "viajante",
  "name": "Nome do usuário",
  "phone": "+5583999999999",
  "bio": "Gosto de viajar",
  "hometown": "Campina Grande"
}
```

`uuid` (até 128 caracteres), `username` (até 50 caracteres) e `name` (até 120) são obrigatórios.
Telefone é opcional e,
quando enviado, deve seguir E.164. `bio` e `hometown` são opcionais. O email vem do token e deve ser
válido, com até 254 caracteres. Papéis e status enviados pelo cliente não alteram os padrões `USER` e `ACTIVE`.

Retorna `201` com o corpo de resposta de usuário abaixo. UID, email ou username já cadastrado retorna
`409`; email e username são únicos sem diferenciar maiúsculas de minúsculas. `auth` e perfil são criados
na mesma transação.

### Login

`POST /auth/login`:

```json
{"uuid":"uid-retornado-pelo-firebase"}
```

Retorna `200` com o perfil existente no formato de resposta abaixo. Perfil ausente retorna `404`; o
frontend deve realizar o cadastro separado. Perfil suspenso retorna `403`. O login não cadastra nem
altera dados automaticamente.

Cadastro e login retornam o mesmo formato:

```json
{
  "id": "UUID interno do usuário",
  "authId": "UUID interno da identidade",
  "uuid": "uid-retornado-pelo-firebase",
  "username": "viajante",
  "name": "Nome do usuário",
  "email": "usuario@example.com",
  "phone": "+5583999999999",
  "bio": "Gosto de viajar",
  "hometown": "Campina Grande",
  "role": "USER",
  "status": "ACTIVE",
  "createdAt": "2026-10-24T12:00:00Z",
  "updatedAt": "2026-10-24T12:00:00Z"
}
```

### Consulta pública de perfil

`GET /users/{id}` recebe o UUID interno do usuário (`id`) no parâmetro `id` e retorna `username`, `name`, `bio` e
`hometown`. Perfil inexistente retorna `404`; perfil suspenso retorna `403` (`User is suspended`).
Este endpoint exige `Authorization: Bearer <firebase-id-token>`.

Exemplo de resposta (`200`):

```json
{
  "username": "viajante",
  "name": "Nome do usuário",
  "bio": "Gosto de viajar",
  "hometown": "Campina Grande"
}
```

### Atualização do próprio perfil

`PATCH /users/me` atualiza parcialmente o perfil associado à identidade do Firebase autenticada. Envie
somente os campos que deseja alterar; `name`, `phone`, `bio` e `hometown` são opcionais:

```json
{
  "name": "Nome atualizado",
  "phone": "+5583999999999",
  "bio": "Gosto de viajar",
  "hometown": "Campina Grande"
}
```

`name` aceita até 120 caracteres e não pode ser vazio quando informado; `phone` é opcional e, quando
informado, deve seguir E.164 (até 32 caracteres). `bio` aceita até 500 caracteres e `hometown` até 120.
O endpoint retorna `200` com o perfil atualizado no mesmo formato da resposta de cadastro e login:

```json
{
  "id": "UUID interno do usuário",
  "authId": "UUID interno da identidade",
  "uuid": "uid-retornado-pelo-firebase",
  "username": "viajante",
  "name": "Nome atualizado",
  "email": "usuario@example.com",
  "phone": "+5583999999999",
  "bio": "Gosto de viajar",
  "hometown": "Campina Grande",
  "role": "USER",
  "status": "ACTIVE",
  "createdAt": "2026-10-24T12:00:00Z",
  "updatedAt": "2026-10-27T12:00:00Z"
}
```

### Criação de viagem

`POST /trips` cria uma viagem vinculada ao perfil associado à identidade do Firebase autenticada.
A viagem guarda nome, origem e período; suas paradas são itinerários, cadastrados à parte.

```json
{
  "name": "Europa 2027",
  "origin": "Campina Grande",
  "startDate": "2027-01-10",
  "endDate": "2027-01-14"
}
```

`name` (não vazio, até 120 caracteres, salvo com `trim()`), `startDate` e `endDate` são obrigatórios;
`origin` é opcional (vazio vira `null`). `endDate` não pode ser anterior a `startDate`. A duração é
calculada (`endDate - startDate + 1`). Nenhum itinerário, dia ou atividade é criado automaticamente.

Exemplo de resposta (`201`):

```json
{
  "id": "UUID interno da viagem",
  "userId": "UUID interno do usuário proprietário",
  "name": "Europa 2027",
  "origin": "Campina Grande",
  "startDate": "2027-01-10",
  "endDate": "2027-01-14",
  "durationDays": 5,
  "createdAt": "2026-10-28T12:00:00Z",
  "updatedAt": "2026-10-28T12:00:00Z"
}
```

Datas ausentes, nome inválido ou datas invertidas retornam `400`; perfil inexistente retorna `404`;
usuário suspenso retorna `403`.

### Edição de viagem

`PATCH /trips/{id}` permite ao proprietário atualizar parcialmente `name`, `origin`, `startDate` e
`endDate`. Campos ausentes ou `null` preservam os valores; `origin` vazio remove a origem. Uma nova data
combina com a outra já existente, e o término não pode preceder o início.

Se o novo período deixar algum itinerário da viagem de fora, a alteração é rejeitada com `409` e a lista
dos itinerários em conflito; ajuste-os antes de encurtar a viagem:

```json
{
  "status": 409,
  "message": "Cannot change trip period: itineraries fall outside the new period",
  "conflicts": [
    {"id": "UUID do itinerário", "name": "Porto", "startDate": "2027-01-12", "endDate": "2027-01-14"}
  ]
}
```

Outro proprietário recebe `403` (`You do not own this trip`); viagem inexistente, `404` (`Trip not found`).
Detalhes de todas as rotas de viagens estão em [docs/api/README.md](docs/api/README.md).

Erros esperados retornam `{"status":400,"message":"Invalid request body"}`, com status e mensagem
correspondentes: `400` para corpo inválido, `401` para token ausente/inválido/expirado ou UID divergente,
`403` para suspensão, `404` para perfil ausente e `409` para duplicidade. Indisponibilidade de Firebase
ou banco retorna `503`; outras violações de integridade retornam `500`, sem expor detalhes internos.

O filtro usa `FirebaseAuth.verifyIdToken`, que valida assinatura, expiração e projeto emissor. Essa
verificação não consulta revogação remota a cada chamada. Renovação de token, recuperação de senha e
logout são gerenciados pelo Firebase no frontend. O backend não armazena tokens ou senhas.
