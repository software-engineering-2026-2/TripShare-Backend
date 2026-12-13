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

A credencial do Firebase é o JSON de uma conta de serviço do projeto usado pelo frontend; a do Foursquare é a Service API Key salva em `.secrets/foursquare.txt`.
Os arquivos em `.secrets/` são somente para leitura e nunca devem ser versionados. A aplicação exige a credencial do Firebase para iniciar.
Sem a chave do Foursquare ela inicia, mas o Feed Explorar (`GET /trips/{id}/explore`) e a inclusão de atração por
`source`/`externalId` (`POST /trips/{id}/cart-items`) respondem `503`. Os comandos de banco e os testes, inclusive os de
integração com PostgreSQL, não precisam dessas credenciais.

| Variável | Uso | Padrão |
| --- | --- | --- |
| `FIREBASE_KEY_PATH` | Caminho da credencial do Firebase lido pela JVM. | `file:../.secrets/firebase.json`; no Compose, `file:/run/secrets/firebase.json`. |
| `FIREBASE_CREDENTIALS_FILE` | Caminho no host do JSON que o Compose monta no container. | `./.secrets/firebase.json` |
| `FOURSQUARE_KEY_PATH` | Caminho da chave do Foursquare lido pela JVM. | `file:../.secrets/foursquare.txt`; se não existir, `file:./.secrets/foursquare.txt`. |
| `FOURSQUARE_TIMEOUT_SECONDS` | Tempo limite, em segundos, de conexão e de resposta do Foursquare. | `5` |
| `DESTINATIONS_TIMEOUT_SECONDS` | Tempo limite, em segundos, de cada busca de cidade no Open-Meteo, que não exige chave. | `5` |
| `APP_LEGAL_TERMS_OF_USE_VERSION` | Versão dos Termos de Uso exigida no cadastro. | `1.0` |
| `APP_LEGAL_PRIVACY_POLICY_VERSION` | Versão da Política de Privacidade exigida no cadastro. | `1.0` |

Todas são opcionais quando os arquivos estão em `.secrets/` na raiz do repositório. Ao sobrescrever um caminho
lido pela JVM, use o prefixo `file:`. O Compose monta somente a credencial do Firebase: o serviço `spring`
ainda não recebe a chave do Foursquare, e as rotas acima respondem `503` no container.

As versões dos termos devem ser iguais às fixadas no frontend. A aplicação não inicia se uma delas estiver vazia,
tiver espaços nas pontas ou passar de 20 caracteres.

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

### IntelliJ IDEA e Lombok

Importe `trip.share/pom.xml` como projeto Maven. Em `Settings > Plugins`, instale ou habilite
o plugin **Lombok** ([Marketplace](https://plugins.jetbrains.com/plugin/6317-lombok));
**Lombok Builder Helper** é outro plugin e não fornece o reconhecimento dos getters e construtores.
Em `Settings > Build, Execution, Deployment > Compiler > Annotation Processors`, mantenha
`Enable annotation processing` habilitado. O `pom.xml` configura a mesma versão do processador
para os fontes principais e os testes.

Após alterar a configuração, use `Reload All Maven Projects` e reinicie a IDE se ela solicitar.

### Maven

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

**O esquema foi remodelado a partir de uma nova `V1__create_schema.sql`, seguida por
`V2__model_planning_requirements.sql`, `V3__move_itinerary_days_to_trips.sql`, `V4__separate_destinations_from_places.sql` e `V5__add_countries_and_manual_destinations.sql`.** Bancos locais criados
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
O planejamento segue `trips → itinerary_days → activities`; as paradas (`itineraries`) e o carrinho (`cart_items`)
também pertencem à viagem. `destinations` guarda os destinos, em geral cidades, e `places` é o catálogo de atrações.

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

