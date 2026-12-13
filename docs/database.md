# TripShare database

Modelo PostgreSQL 16 focado no planejamento de viagens. O esquema foi remodelado do zero em
`V1__create_schema.sql`, que substitui as antigas V1–V8 (catálogo de destinos, comunidade, moderação e
ranking). `V2__model_planning_requirements.sql` acrescenta o que os requisitos `RF-01`–`RF-05` e `RF-08`–`RF-17` da
[especificação](especificacao-do-projeto.md) exigem: aceite de termos, destino opcional, detalhes e horários
de locais, interesses e preferências, carrinho, restrições de horário, janela diária e duração das atividades.

A V3 vincula os dias diretamente à viagem. A cadeia do roteiro é `trips → itinerary_days → activities`. As paradas (`itineraries`) também pertencem à viagem. Os itens ainda sem horário
ficam em `cart_items` (carrinho global da viagem ou carrinho de um dia). `interests` é a lista de referência de interesses e `auth`/`users`
guardam a identidade Firebase e o perfil.

A V4 separa cidades de atrações. O usuário escolhe um **destino** (`destinations`, em geral uma cidade) e, a partir
dele, os **locais** que quer visitar (`places`). O carrinho e as atividades só apontam para locais; a viagem e as
paradas, só para destinos.

As entidades JPA de `trip.share/.../models/` mapeiam todas as tabelas e são validadas pelo Hibernate
(`ddl-auto=validate`) na inicialização. O roteiro diário possui [rotas de consulta e salvamento](api/README.md).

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
| V2 | Requisitos de planejamento: `terms_acceptances`, `interests` (com as 7 linhas de referência), `trip_interests`, `place_opening_hours`, `cart_items`; colunas novas em `places`, `trips`, `itinerary_days` e `activities`; migra atividades sem horário para o carrinho e substitui `activities.ends_at` por `duration_minutes` |
| V3 | Dias vinculados à viagem, consolidação de duplicatas, preenchimento de datas ausentes, revisão do roteiro, posição das atividades e preservação de coordenadas e estimativas no carrinho. |
| V4 | `destinations` separada de `places`; `trips` e `itineraries` passam a apontar para `destinations` (`destination_id`), e `places` ganha um destino opcional. |
| V5 | `countries` (250 linhas de referência), ligada a `destinations.country_code`; destinos manuais, sem `external_id` e com o autor em `created_by`. |

O histórico fica em `flyway_schema_history`. Cada inicialização valida checksums e aplica apenas
versões pendentes, sob o bloqueio de migração do Flyway. `clean` e baseline automática estão
desabilitados. Migrações fora de ordem, scripts com nome inválido, versões ausentes/mais recentes no
banco e checksums diferentes interrompem a execução. Hibernate usa `validate`: não cria nem modifica tabelas.

Para evoluir, adicione `V6__description.sql` e siga a ordem de versões. Nunca edite migrations já aplicadas.

A V3 consolida dias legados repetidos da mesma viagem quando suas janelas são iguais.
Atividades e itens do carrinho são transferidos ao dia canônico antes da remoção das duplicatas.
Janelas conflitantes interrompem a migração e devem ser resolvidas antes de aplicar a V3.

A V4 **descarta** as cidades que estavam em `places`: apaga os locais ligados a paradas ou a viagens que não sejam
usados por atividades ou pelo carrinho. Viagens, paradas, roteiros e carrinhos são preservados, mas ficam sem destino.
Não há cópia, porque os registros antigos podem não ter os dados obrigatórios de um destino.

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

As cargas em migration são as listas de referência `countries` (V5) e `interests` (V2), que fazem parte do esquema: as
preferências e os locais apontam para ela por FK. Dados de demonstração nunca vão para migrations.

`scripts/seeds/demo.sql` contém fixtures explicitamente fictícias, separadas do JAR e das migrations.
O script só as executa com `--demo` e `APP_ENV=development` (padrão local). O seed usa transação,
bloqueio de concorrência, UUIDs estáveis e `ON CONFLICT DO NOTHING`; repetições não duplicam dados
nem sobrescrevem edições.

São criadas as contas `demo_alex`, `demo_sam` e `demo_admin`, com emails no domínio reservado
`example.invalid`; a última tem papel ADMIN. As identidades `demo-only-*` são UIDs fictícios e não
habilitam login Firebase. O seed cria dois destinos e três locais de origem `DEMO`: um museu (com categoria,
interesse, duração estimada e horários de terça a domingo), uma praia e um mirante sem destino. Cria também o aceite de termos de `demo_alex` e uma viagem dele com
dois itinerários, cinco dias, três atividades (uma manual), dois interesses e dois itens no carrinho: um no
carrinho de um dia e outro no carrinho global, com janela de visita. A viagem tem um destino fixo, e cada parada, o seu. Nunca use essas contas em produção.

## Modelo

| Tabela | Papel | Pai |
|---|---|---|
| `auth` | Identidade Firebase (`uuid` = UID opaco, não um UUID PostgreSQL) | — |
| `users` | Perfil do usuário; `auth_id` obrigatório e único | `auth` |
| `terms_acceptances` | Aceite de uma versão dos Termos de Uso ou da Política de Privacidade (RF-01) | `users` |
| `interests` | Lista de referência de interesses (RF-09) | — |
| `countries` | Lista de referência de países: códigos de duas e três letras e nome em inglês (RF-04) | — |
| `destinations` | Destinos escolhidos para viagens e paradas, em geral cidades (RF-04), com coordenadas obrigatórias. Vêm do provedor ou são digitados pelo usuário | `countries`, `users` (autor, opcional) |
| `places` | Catálogo de atrações e pontos de interesse, normalmente de um provedor externo (`source`, `external_id`), com detalhes opcionais: categoria, interesse, bairro, foto, duração estimada e nível de preço (RF-08, RF-09) | `destinations` (opcional) |
| `place_opening_hours` | Intervalos de funcionamento de um local por dia da semana (RF-08, RF-12) | `places` |
| `trips` | Viagem como um todo: nome, origem, período e destino fixo opcional (RF-04) | `users`, `destinations` (opcional) |
| `trip_interests` | Preferências opcionais da viagem (suporte opcional fora do Plano B) | `trips`, `interests` |
| `itineraries` | Cada parada da viagem (ex.: "Lisboa"), com período próprio e destino opcional | `trips`, `destinations` (opcional) |
| `itinerary_days` | Um registro por data da viagem, com horário de saída e retorno (padrão 08:00–20:00) | `trips` |
| `activities` | Atividade agendada em um dia: horário de início, duração, restrição e estimativas | `itinerary_days` |
| `cart_items` | Item não alocado: sem dia (carrinho global) ou com dia e sem horário (carrinho do dia), com duração e restrição (RF-10–RF-12) | `trips`, `itinerary_days` |

Decisões de modelagem:

- Destinos e locais são tabelas separadas. As FKs impedem, no próprio banco, uma cidade no carrinho ou um museu
  como destino. Um destino exige país e coordenadas, usados na busca do Feed Explorar; um local aceita dados ausentes.
- `places.destination_id` é opcional e registra o destino da viagem que importou o local. Não é uma restrição: o
  usuário pode visitar um local de uma cidade vizinha, e um local compartilhado mantém o destino da primeira importação.
- `municipality` diferencia destinos homônimos da mesma região. O nome do país fica em `countries`, pois depende de
  `country_code`; assim, não varia conforme o texto enviado pelo provedor.
- `destinations` começa vazia e é preenchida conforme os usuários escolhem destinos; a busca a consulta antes do
  provedor. O par `source` + `external_id` impede salvar o mesmo destino duas vezes.
- Um destino manual (`source = 'MANUAL'`) não tem `external_id` e só aparece na busca do autor (`created_by`).
- O destino fixo da viagem é opcional (`trips.destination_id`). Cada parada também pode ter o seu
  (`itineraries.destination_id`). A FK da viagem é `RESTRICT`: como a viagem não guarda um nome próprio do destino,
  um destino em uso não pode ser apagado.
- Destino e roteiro foram fundidos em `itineraries`, pois eram 1:1 e repetiam as mesmas datas.
- Datas de viagem e de itinerário são obrigatórias. Não existe mais viagem só com duração; a duração é
  calculada (`end_date - start_date + 1`).
- `itinerary_days.day` é `date`, permitindo ordenar, validar o intervalo e montar calendário. O "dia N" da
  viagem é calculado na consulta (`day - trips.start_date + 1`).
- Carrinho e roteiro são tabelas separadas. Um item **sem horário** é `cart_items` (sem dia = carrinho global;
  com dia = carrinho do dia). Ao receber horário, a aplicação o move para `activities`; ao voltar aos não
  alocados (RF-15), faz o inverso. Os dois guardam nome, local, descrição, duração e restrição. O contador
  do carrinho é um `COUNT` (sem coluna desnormalizada). O mesmo local pode aparecer mais de uma vez
  (o RF-10 permite duplicar após confirmação).
- Toda atividade tem `starts_at` e `duration_minutes`; o término é calculado (`starts_at + duração`) e não é
  armazenado. Os horários são `time` locais ao destino; a data vem do dia. Atividades que cruzam a meia-noite
  ou fusos (voos) não são representáveis sem mudar para `timestamptz`.
- `activities.description` guarda as observações do roteiro. `travel_minutes` é o deslocamento estimado antes da
  atividade (nulo = desconhecido) e `estimate_pending` marca estimativas que exigem revisão (RF-13).
- Restrição de horário (RF-12): `time_constraint` = `FREE`, `FIXED_START` (só `constraint_start`) ou `WINDOW`
  (`constraint_start` e `constraint_end`, com janela ≥ duração). Fica nas duas tabelas, porque acompanha o item.
- Cada dia tem `departure_time` e `return_time` (padrão 08:00 e 20:00, saída antes do retorno).
- Interesses são uma tabela de referência, e não um CHECK repetido: permite manter uma lista consultável e
  `trip_interests` e `places.interest_code` apontam para ela.
- Detalhes de local ausentes ficam `NULL` ("Não informado", RF-08). `price_level` segue a escala 1–4 do
  provedor. Em `place_opening_hours`, `weekday` segue a ISO 8601 (1 = segunda) e `closes_at < opens_at`
  representa um horário que passa da meia-noite.
- O roteiro gerado (RF-13) é gravado direto, sem estado de rascunho: não há publicação, e a geração roda em
  transação, então uma falha preserva o roteiro anterior.
- Itinerários da mesma viagem podem se sobrepor (ex.: o dia da troca de cidade).

## Convenções e integridade

- UUID nativo em todas as PKs (`gen_random_uuid()`); nomes de tabelas no plural; constraints com prefixos
  `pk_`, `fk_`, `uq_`, `ck_`, `idx_` e `trg_`.
- `created_at` e `updated_at` são `timestamptz`; o trigger `touch_updated_at()` mantém `updated_at`.
  `version` em `users` e `trips` serve ao controle otimista com `@Version`.
- Nomes não podem ser vazios (`btrim(...) <> ''`). Email e username têm índices únicos em `lower(...)`.
- Coordenadas de `destinations` são obrigatórias. As de `places`, `activities` e `cart_items` são um par completo dentro dos limites geográficos, ou ambas nulas.
- Durações (`activities`, `cart_items`, `places.estimated_duration_minutes`) ficam entre 1 e 1440 minutos;
  `travel_minutes ≥ 0`; `price_level` entre 1 e 4; `weekday` entre 1 e 7; `departure_time < return_time`.
- A forma da restrição de horário é verificada por CHECK nas duas tabelas, inclusive janela ≥ duração.
- Regras entre tabelas, garantidas por trigger com `SQLSTATE 23514` (`check_violation`):
  1. O período de `itineraries` fica dentro do período da `trip` (`trg_itineraries_period`).
  2. `itinerary_days.day` fica dentro do período da viagem (`trg_itinerary_days_period`).
  3. Encurtar uma viagem que deixaria paradas ou dias de fora é bloqueado (`trg_trips_period`).
  4. O dia de um item do carrinho pertence à mesma viagem (`trg_cart_items_day`).
  O serviço preserva dias planejados e devolve `409` com as datas em conflito. Para reduzir o período, ajuste as paradas e libere os dias afetados.
- Sobreposição de horários entre atividades do mesmo dia, excesso sobre o horário de retorno e horário fora do
  funcionamento **não** são verificados pelo banco: pelos RFs, geram aviso na aplicação, não bloqueio.
- Firebase é responsável pelas credenciais e tokens. Não persistir senhas, tokens originais ou chaves de serviço.

## Exclusão

| Ação | Efeito |
|---|---|
| Excluir `countries` | Bloqueado se usado por um destino |
| Excluir `users` | Remove suas viagens, toda a cadeia abaixo e seus aceites de termos (`ON DELETE CASCADE`). Seus destinos manuais permanecem, sem autor, e deixam de aparecer em buscas |
| Excluir `trips` | Remove itinerários, dias, atividades, itens do carrinho e preferências |
| Excluir `itineraries` | Remove a parada e preserva dias, atividades e carrinho |
| Excluir `itinerary_days` | Remove atividades; os itens do carrinho do dia voltam ao carrinho global (`SET NULL`) |
| Excluir `destinations` | Bloqueado se for destino de uma viagem. Caso contrário, `destination_id` de itinerários e locais vira `NULL` |
| Excluir `places` | Remove seus horários, e `place_id` de atividades e itens do carrinho vira `NULL`, preservando nome e coordenadas próprios |
| Excluir `interests` | Bloqueado se usado em preferências; `places.interest_code` vira `NULL` |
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
SELECT d.day, d.day - t.start_date + 1 AS day_number,
       a.starts_at, a.duration_minutes, a.name AS activity
FROM trips t
JOIN itinerary_days d ON d.trip_id = t.id
LEFT JOIN activities a ON a.itinerary_day_id = d.id
WHERE t.id = :'trip_id'::uuid
ORDER BY d.day, a.starts_at NULLS LAST, a.position, a.id;

-- Pontos do mapa: coordenadas da atividade ou, na falta, do local do catálogo.
SELECT a.id, a.name, coalesce(a.latitude, p.latitude) AS latitude, coalesce(a.longitude, p.longitude) AS longitude
FROM activities a
JOIN itinerary_days d ON d.id = a.itinerary_day_id
LEFT JOIN places p ON p.id = a.place_id
WHERE d.trip_id = :'trip_id'::uuid
  AND coalesce(a.latitude, p.latitude) IS NOT NULL;

-- Itens não alocados (RF-11): carrinho global primeiro, depois o de cada dia (idx_cart_items_trip).
SELECT c.id, c.name, c.duration_minutes, c.time_constraint, c.constraint_start, c.constraint_end, d.day
FROM cart_items c
LEFT JOIN itinerary_days d ON d.id = c.itinerary_day_id
WHERE c.trip_id = :'trip_id'::uuid
ORDER BY d.day NULLS FIRST, c.created_at, c.id;

-- Contador do carrinho no cabeçalho.
SELECT count(*) FROM cart_items WHERE trip_id = :'trip_id'::uuid;

-- Roteiro de um dia com término calculado e a janela de saída/retorno.
SELECT a.name, a.starts_at, a.starts_at + make_interval(mins => a.duration_minutes) AS ends_at,
       a.travel_minutes, a.estimate_pending, d.departure_time, d.return_time
FROM activities a
JOIN itinerary_days d ON d.id = a.itinerary_day_id
WHERE d.id = :'day_id'::uuid
ORDER BY a.starts_at, a.id;
```

## Testes

```bash
# Sem Docker: inicialização JPA com H2; não valida SQL PostgreSQL.
./mvnw clean verify

# Docker obrigatório: migrations e testes de banco com Testcontainers.
./mvnw verify -Pdatabase-it
```

Testcontainers inicia PostgreSQL temporário e não utiliza o volume do desenvolvimento. `DatabaseMigrationIT`
cobre as migrations (inclusive a migração de dados V1 → V2, V3 → V4 e V4 → V5), checksums, seeds, constraints, triggers de
período e do carrinho, cascatas e a existência de índice para cada FK; `TripManagementPostgresIT` e
`PlaceRepositoryPostgresIT` exercitam as rotas e consultas contra o esquema real.

Os testes com H2 criam as tabelas a partir das entidades e usam `NON_KEYWORDS=DAY` na URL, porque `day` é
palavra reservada no H2 (no PostgreSQL não é). Eles não executam os triggers do banco.

## Diagrama de relacionamentos

Os arquivos `tripshare_erd.png`/`.svg` retratam apenas a V1. O diagrama abaixo é a referência atual.

```mermaid
erDiagram
    auth ||--o| users : identifies
    users ||--o{ terms_acceptances : accepts
    users ||--o{ trips : owns
    countries ||--o{ destinations : "located in"
    users |o--o{ destinations : "typed manually"
    destinations |o--o{ trips : "destination of"
    trips ||--o{ trip_interests : prefers
    interests ||--o{ trip_interests : "chosen in"
    interests |o--o{ places : classifies
    places ||--o{ place_opening_hours : opens
    trips ||--o{ itineraries : has
    destinations |o--o{ itineraries : locates
    destinations |o--o{ places : "has attractions"
    trips ||--o{ itinerary_days : "has days"
    itinerary_days ||--o{ activities : schedules
    places |o--o{ activities : references
    trips ||--o{ cart_items : "global cart"
    itinerary_days |o--o{ cart_items : "day cart"
    places |o--o{ cart_items : references

    trips {
        uuid id PK
        uuid user_id FK
        uuid destination_id FK "nullable"
        varchar name
        varchar origin
        date start_date
        date end_date
    }
    itineraries {
        uuid id PK
        uuid trip_id FK
        uuid destination_id FK "nullable"
        varchar name
        date start_date
        date end_date
    }
    itinerary_days {
        uuid id PK
        uuid trip_id FK
        date day
        time departure_time
        time return_time
    }
    activities {
        uuid id PK
        uuid itinerary_day_id FK
        uuid place_id FK "nullable"
        varchar name
        time starts_at
        smallint duration_minutes
        smallint travel_minutes "nullable"
        boolean estimate_pending
        text time_constraint
    }
    cart_items {
        uuid id PK
        uuid trip_id FK
        uuid itinerary_day_id FK "nullable"
        uuid place_id FK "nullable"
        varchar name
        smallint duration_minutes
        text time_constraint
    }
    countries {
        char code PK
        char iso3
        varchar name
    }
    destinations {
        uuid id PK
        text source
        text external_id "nullable"
        uuid created_by FK "nullable"
        text name
        text municipality "nullable"
        text region "nullable"
        char country_code FK
        numeric latitude
        numeric longitude
    }
    places {
        uuid id PK
        uuid destination_id FK "nullable"
        text name
        text category "nullable"
        varchar interest_code FK "nullable"
        smallint estimated_duration_minutes "nullable"
        smallint price_level "nullable"
    }
```

## Fora do esquema atual

Publicação, compartilhamento, avaliações, favoritos, comentários, seguidores, moderação e ranking foram
removidos na remodelação e estão fora do escopo atual do produto. Rotas e trechos entre atividades
(geometria do deslocamento) também não são armazenados: o RF-13 só exige o tempo estimado
(`activities.travel_minutes`).

O dicionário completo de colunas, tipos, valores padrão e constraints está em [database-dictionary.md](database-dictionary.md).
