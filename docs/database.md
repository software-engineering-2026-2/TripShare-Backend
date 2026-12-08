# TripShare database

Modelo PostgreSQL 16 focado no planejamento de viagens. O esquema foi remodelado do zero: a migration
única `V1__create_schema.sql` substitui as antigas V1–V8, que modelavam também catálogo de destinos,
comunidade, moderação e ranking.

A cadeia de planejamento é `trips → itineraries → itinerary_days → activities`. `places` é o catálogo
de locais (cidades ou pontos de interesse) e `auth`/`users` guardam a identidade Firebase e o perfil.

As entidades JPA `Trip`, `Itinerary`, `ItineraryDay`, `Activity` e `Place` mapeiam essas tabelas e são
validadas pelo Hibernate (`ddl-auto=validate`) na inicialização.

## Executar

Com Docker em execução, entre em `trip.share/`. Opcionalmente copie `.env.example` para `.env` e
ajuste a configuração. Nunca versione credenciais reais.

```bash
# Banco disponível e atualizado, sem executar a aplicação
./scripts/database.sh start

# Verificar histórico e versões pendentes
./scripts/database.sh status

# Reiniciar e verificar migrations novamente
./scripts/database.sh restart

# Aplicar novas versões sem reiniciar PostgreSQL
./scripts/database.sh migrate

# Inserir demonstração explicitamente, somente em desenvolvimento
./scripts/database.sh start --demo

# Aplicação Java local: Compose fornece a conexão; Spring executa Flyway antes do JPA
./mvnw spring-boot:run

# Aplicação completa em containers: PostgreSQL -> migrate -> spring
docker compose --profile app up --build

# Encerrar containers preservando dados
docker compose --profile app down
```

Os comandos do script funcionam a partir de qualquer diretório. `migrate` e `status` pressupõem
que PostgreSQL já esteja disponível. Para `restart`, encerre primeiro a aplicação local para não
executar operações contra um banco em reinicialização. O comando não encerra processos Java externos.

O contrato de atualização automática cobre os comandos do projeto, a execução completa do Compose e
a inicialização do Spring Boot. `docker start`, `docker restart`, o botão do Docker Desktop e
`docker compose up postgres` isoladamente não executam o migrador. Use o script para iniciar só o banco.

### Conexão

| Ambiente | Host | Configuração |
|---|---|---|
| Java local com suporte Compose | Porta publicada em localhost | Descoberta automática pelo Spring |
| Java em container | `postgres:5432` | `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` |
| Migrador em container | `postgres:5432` | `FLYWAY_URL/USER/PASSWORD` |
| Teste de inicialização | H2 em memória | Perfil Spring `test`, Flyway desabilitado |
| Testes de banco | PostgreSQL 16 temporário | Testcontainers, esquemas isolados |

Os padrões `mydatabase` e `postgres/postgres` são exclusivamente de desenvolvimento. Configure
variáveis de ambiente ou `.env`. Alterar essas variáveis não altera usuários/senhas já existentes
em um volume PostgreSQL inicializado: alterações de credenciais existentes exigem operação administrativa.
Não execute o Dockerfile isoladamente esperando que ele forneça banco ou credenciais.
Em produção, use usuários distintos com os privilégios necessários à aplicação e às migrations;
não use a conta administrativa de desenvolvimento nem exponha a porta do banco publicamente.
`SPRING_PORT` permite mudar a porta HTTP publicada. Para executar projetos Compose isolados na mesma
máquina, ajuste também `COMPOSE_PROJECT_NAME`, `POSTGRES_CONTAINER_NAME`, `SPRING_CONTAINER_NAME` e as portas.

## Versionamento e recuperação

Flyway 12.4.0 é gerenciado pelo Spring Boot 4.1.1. O starter e o módulo PostgreSQL habilitam a
integração da aplicação. O estágio Docker `migrate` usa o mesmo projeto Maven e a mesma versão,
sem exigir uma imagem Flyway AMD64 em máquinas ARM64. Os arquivos SQL são montados somente para leitura
nesse serviço, permitindo que `migrate` e `status` enxerguem as versões do checkout atual.
O Maven do migrador opera offline, com dependências previamente resolvidas durante o build.

| Versão | Responsabilidade |
|---|---|
| V1 | Esquema completo: identidade, catálogo de locais, planejamento de viagens, triggers de `updated_at` e de períodos |

O histórico fica em `flyway_schema_history`. Cada inicialização valida checksums e aplica apenas
versões pendentes, sob o bloqueio de migração do Flyway. `clean` e baseline automática estão
desabilitados. Migrações fora de ordem, scripts com nome inválido, versões ausentes/mais recentes no
banco e checksums diferentes interrompem a execução. Hibernate usa `validate`: não cria nem modifica tabelas.

Para evoluir, adicione `V2__description.sql`, depois V3 etc. Nunca edite migrations já aplicadas.
Uma migration PostgreSQL transacional com erro é revertida; investigue antes de repetir. Não use
`repair` para esconder divergências de scripts.

### Reset obrigatório após a remodelação

Bancos criados com as antigas V1–V8 têm esse histórico em `flyway_schema_history` e falham na
validação contra a nova V1. Em desenvolvimento, recrie o volume (isto **apaga os dados locais**):

```bash
cd trip.share
docker compose --profile tools down -v
./scripts/database.sh start
```

Se houver dados a preservar, faça um `pg_dump` antes. Não há migração de dados do esquema antigo.

## Seeds

Não há dados de referência em migrations.

`scripts/seeds/demo.sql` contém fixtures explicitamente fictícias, separadas do JAR e das migrations.
O script só as executa com `--demo` e `APP_ENV=development` (padrão local). O seed usa transação,
bloqueio de concorrência, UUIDs estáveis e `ON CONFLICT DO NOTHING`; repetições não duplicam dados
nem sobrescrevem edições.

São criadas as contas `demo_alex`, `demo_sam` e `demo_admin`, com emails no domínio reservado
`example.invalid`; a última tem papel ADMIN. As identidades `demo-only-*` são UIDs fictícios e não
habilitam login Firebase. O seed cria três locais de origem `DEMO` e uma viagem de `demo_alex` com
dois itinerários, três dias e três atividades. Nunca use essas contas em produção.

## Modelo

| Tabela | Papel | Pai |
|---|---|---|
| `auth` | Identidade Firebase (`uuid` = UID opaco, não um UUID PostgreSQL) | — |
| `users` | Perfil do usuário; `auth_id` obrigatório e único | `auth` |
| `places` | Catálogo de cidades e pontos de interesse, normalmente de um provedor externo (`source`, `external_id`) | — |
| `trips` | Viagem como um todo: nome, origem e período | `users` |
| `itineraries` | Cada parada da viagem (ex.: "Lisboa"), com período próprio e local opcional do catálogo | `trips` |
| `itinerary_days` | Um registro por data do itinerário | `itineraries` |
| `activities` | O que acontece em cada dia, com horários locais e local opcional | `itinerary_days` |

Decisões de modelagem:

- O destino da viagem é a lista de `itineraries`; `trips` guarda apenas a `origin`.
- Destino e roteiro foram fundidos em `itineraries`, pois eram 1:1 e repetiam as mesmas datas.
- Datas de viagem e de itinerário são obrigatórias. Não existe mais viagem só com duração; a duração é
  calculada (`end_date - start_date + 1`).
- `itinerary_days.day` é `date`, permitindo ordenar, validar o intervalo e montar calendário. O "dia N" da
  viagem é calculado na consulta (`day - trips.start_date + 1`).
- `activities.starts_at`/`ends_at` são `time`, locais ao destino; a data vem do dia. Atividades que cruzam a
  meia-noite ou fusos (voos) não são representáveis sem mudar para `timestamptz`.
- Itinerários da mesma viagem podem se sobrepor (ex.: o dia da troca de cidade).

## Convenções e integridade

- UUID nativo em todas as PKs (`gen_random_uuid()`); nomes de tabelas no plural; constraints com prefixos
  `pk_`, `fk_`, `uq_`, `ck_`, `idx_` e `trg_`.
- `created_at` e `updated_at` são `timestamptz`; o trigger `touch_updated_at()` mantém `updated_at`.
  `version` em `users` e `trips` serve ao controle otimista com `@Version`.
- Nomes não podem ser vazios (`btrim(...) <> ''`). Email e username têm índices únicos em `lower(...)`.
- Coordenadas (`places`, `activities`) são um par completo dentro dos limites geográficos, ou ambas nulas.
- `ends_at > starts_at` quando ambos estão preenchidos.
- Regras entre tabelas, garantidas por trigger com `SQLSTATE 23514` (`check_violation`):
  1. O período de `itineraries` fica dentro do período da `trip` (`trg_itineraries_period`).
  2. `itinerary_days.day` fica dentro do período do itinerário (`trg_itinerary_days_period`).
  3. Encurtar uma viagem que deixaria itinerários de fora é bloqueado (`trg_trips_period`).
  4. Encurtar um itinerário que deixaria dias de fora é bloqueado (`trg_itineraries_period`).
  Antes de encurtar, ajuste ou remova os filhos na mesma transação.
- Sobreposição de horários entre atividades do mesmo dia **não** é verificada pelo banco.
- Firebase é responsável pelas credenciais e tokens. Não persistir senhas, tokens originais ou chaves de serviço.

## Exclusão

| Ação | Efeito |
|---|---|
| Excluir `users` | Remove suas viagens e toda a cadeia abaixo (`ON DELETE CASCADE`) |
| Excluir `trips` | Remove itinerários, dias e atividades |
| Excluir `itineraries` | Remove dias e atividades |
| Excluir `itinerary_days` | Remove atividades |
| Excluir `places` | `itineraries.place_id` e `activities.place_id` viram `NULL`; nome e coordenadas próprios são preservados |
| Excluir `auth` | Bloqueado enquanto houver `users` referenciando |

## Consultas de referência

Use parâmetros preparados em Java; os valores abaixo são parâmetros psql para exemplos interativos.

```sql
-- Viagens do usuário, mais recentes primeiro (idx_trips_user).
SELECT id, name, origin, start_date, end_date, end_date - start_date + 1 AS duration_days
FROM trips
WHERE user_id = :'user_id'::uuid
ORDER BY start_date DESC, id
LIMIT 20;

-- Roteiro completo de uma viagem, em ordem cronológica, com o "dia N".
SELECT i.name AS itinerary, d.day, d.day - t.start_date + 1 AS day_number,
       a.starts_at, a.ends_at, a.name AS activity
FROM trips t
JOIN itineraries i ON i.trip_id = t.id
JOIN itinerary_days d ON d.itinerary_id = i.id
LEFT JOIN activities a ON a.itinerary_day_id = d.id
WHERE t.id = :'trip_id'::uuid
ORDER BY d.day, a.starts_at NULLS LAST, a.name;

-- Pontos do mapa: coordenadas da atividade ou, na falta, do local do catálogo.
SELECT a.id, a.name, coalesce(a.latitude, p.latitude) AS latitude, coalesce(a.longitude, p.longitude) AS longitude
FROM activities a
JOIN itinerary_days d ON d.id = a.itinerary_day_id
JOIN itineraries i ON i.id = d.itinerary_id
LEFT JOIN places p ON p.id = a.place_id
WHERE i.trip_id = :'trip_id'::uuid
  AND coalesce(a.latitude, p.latitude) IS NOT NULL;
```

## Testes

```bash
# Sem Docker: inicialização JPA com H2; não valida SQL PostgreSQL.
./mvnw clean verify

# Docker obrigatório: migrations e testes de banco com Testcontainers.
./mvnw verify -Pdatabase-it
```

Testcontainers inicia PostgreSQL temporário e não utiliza o volume do desenvolvimento. `DatabaseMigrationIT`
cobre a migration, checksums, seeds, constraints, triggers de período e cascatas; `TripManagementPostgresIT` e
`PlaceRepositoryPostgresIT` exercitam as rotas e consultas contra o esquema real.

Os testes com H2 criam as tabelas a partir das entidades e usam `NON_KEYWORDS=DAY` na URL, porque `day` é
palavra reservada no H2 (no PostgreSQL não é). Eles não executam os triggers do banco.

## Diagrama de relacionamentos

```mermaid
erDiagram
    auth ||--o| users : identifies
    users ||--o{ trips : owns
    trips ||--o{ itineraries : has
    places |o--o{ itineraries : locates
    itineraries ||--o{ itinerary_days : "divided into"
    itinerary_days ||--o{ activities : contains
    places |o--o{ activities : references

    trips {
        uuid id PK
        uuid user_id FK
        varchar name
        varchar origin
        date start_date
        date end_date
    }
    itineraries {
        uuid id PK
        uuid trip_id FK
        uuid place_id FK "nullable"
        varchar name
        text description
        date start_date
        date end_date
    }
    itinerary_days {
        uuid id PK
        uuid itinerary_id FK
        date day
    }
    activities {
        uuid id PK
        uuid itinerary_day_id FK
        uuid place_id FK "nullable"
        varchar name
        text description
        time starts_at
        time ends_at
        numeric latitude
        numeric longitude
    }
```

## Fora do esquema atual

Foram removidos e serão remodelados quando houver API para eles: destinos como catálogo próprio,
categorias e preferências de viagem, ritmos e meios de transporte, horários e imagens de locais,
trechos entre atividades, publicação/visibilidade, cópia de roteiros, curtidas, votos, notas,
favoritos, comentários, imagens de roteiros, seguidores, notificações, denúncias, moderação,
projeções públicas e ranking. Os requisitos correspondentes (por exemplo RF-006 a RF-012 da
[especificação](especificacao-do-projeto.md)) não têm suporte no banco no momento.

O dicionário completo de colunas, tipos, valores padrão e constraints está em [database-dictionary.md](database-dictionary.md).
