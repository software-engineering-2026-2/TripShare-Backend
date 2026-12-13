# Dicionário de dados — TripShare

PostgreSQL 16, migrations `V1__create_schema.sql`, `V2__model_planning_requirements.sql`, `V3__move_itinerary_days_to_trips.sql`, `V4__separate_destinations_from_places.sql` e `V5__add_countries_and_manual_destinations.sql`. Gerado a partir do catálogo real; SQL versionado é a fonte de verdade.

Ver [modelo, regras e diagrama](database.md). `NULL` representa informação opcional ou desconhecida.

Índices de PK/UNIQUE não são repetidos na lista de índices adicionais. Triggers de integridade
retornam `SQLSTATE 23514`.

## activities

Atividade agendada no roteiro de um dia (RF-14, RF-15). Sempre tem horário de início; o término é calculado (`starts_at + duration_minutes`). Horários são locais ao destino; a data vem de `itinerary_days.day`. `place_id` liga a atividade a um local do catálogo, sem substituir nome e coordenadas próprios. `description` guarda as observações. `travel_minutes` e `estimate_pending` registram estimativas de deslocamento e pendências do roteiro inteligente (RF-13). As colunas `time_constraint`, `constraint_start` e `constraint_end` repetem a restrição de horário do item do carrinho (RF-12).

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `itinerary_day_id` | `uuid` | Não | `—` |
| `place_id` | `uuid` | Sim | `—` |
| `name` | `character varying(160)` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `starts_at` | `time without time zone` | Não | `—` |
| `position` | `integer` | Não | `0` |
| `latitude` | `numeric(9,6)` | Sim | `—` |
| `longitude` | `numeric(9,6)` | Sim | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `duration_minutes` | `smallint` | Não | `—` |
| `travel_minutes` | `smallint` | Sim | `—` |
| `estimate_pending` | `boolean` | Não | `false` |
| `time_constraint` | `text` | Não | `'FREE'::text` |
| `constraint_start` | `time without time zone` | Sim | `—` |
| `constraint_end` | `time without time zone` | Sim | `—` |

Constraints:

```sql
ck_activities_coordinates: CHECK ((((latitude IS NULL) AND (longitude IS NULL)) OR ((latitude IS NOT NULL) AND (longitude IS NOT NULL) AND ((latitude >= ('-90'::integer)::numeric) AND (latitude <= (90)::numeric)) AND ((longitude >= ('-180'::integer)::numeric) AND (longitude <= (180)::numeric)))));
ck_activities_duration: CHECK (((duration_minutes >= 1) AND (duration_minutes <= 1440)));
ck_activities_name: CHECK ((btrim((name)::text) <> ''::text));
ck_activities_time_constraint: CHECK ((((time_constraint = 'FREE'::text) AND (constraint_start IS NULL) AND (constraint_end IS NULL)) OR ((time_constraint = 'FIXED_START'::text) AND (constraint_start IS NOT NULL) AND (constraint_end IS NULL)) OR ((time_constraint = 'WINDOW'::text) AND (constraint_start IS NOT NULL) AND (constraint_end IS NOT NULL) AND ((constraint_end - constraint_start) >= make_interval(mins => (duration_minutes)::integer)))));
ck_activities_position: CHECK (position >= 0);
ck_activities_travel: CHECK ((travel_minutes >= 0));
fk_activities_day: FOREIGN KEY (itinerary_day_id) REFERENCES itinerary_days(id) ON DELETE CASCADE;
fk_activities_place: FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE SET NULL;
pk_activities: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_activities_day ON public.activities USING btree (itinerary_day_id, starts_at, position, id);
CREATE INDEX idx_activities_place ON public.activities USING btree (place_id);
```

Triggers:

```sql
CREATE TRIGGER trg_activities_updated_at BEFORE UPDATE ON public.activities FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## auth

Identidade Firebase. `uuid` contém um UID textual opaco, não um UUID PostgreSQL.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `uuid` | `character varying(128)` | Não | `—` |

Constraints:

```sql
ck_auth_uuid: CHECK ((btrim((uuid)::text) <> ''::text));
pk_auth: PRIMARY KEY (id);
uq_auth_uuid: UNIQUE (uuid);
```

## cart_items

Itens não alocados da viagem (RF-10, RF-11): sem `itinerary_day_id`, ficam no carrinho global; com dia, no carrinho daquele dia. Ao ganhar horário no roteiro, o item vira uma `activities`. A restrição de horário (RF-12) é livre (`FREE`), início fixo (`FIXED_START`) ou janela (`WINDOW`), e a janela não pode ser menor que a duração. Excluir o dia devolve o item ao carrinho global; excluir a viagem remove o carrinho.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `trip_id` | `uuid` | Não | `—` |
| `itinerary_day_id` | `uuid` | Sim | `—` |
| `place_id` | `uuid` | Sim | `—` |
| `name` | `character varying(160)` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `latitude` | `numeric(9,6)` | Sim | `—` |
| `longitude` | `numeric(9,6)` | Sim | `—` |
| `travel_minutes` | `smallint` | Sim | `—` |
| `estimate_pending` | `boolean` | Não | `false` |
| `duration_minutes` | `smallint` | Não | `—` |
| `time_constraint` | `text` | Não | `'FREE'::text` |
| `constraint_start` | `time without time zone` | Sim | `—` |
| `constraint_end` | `time without time zone` | Sim | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |

Constraints:

```sql
ck_cart_items_travel: CHECK (travel_minutes >= 0);
ck_cart_items_coordinates: CHECK (
    (latitude IS NULL AND longitude IS NULL) OR
    (latitude IS NOT NULL AND longitude IS NOT NULL AND
     latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180)
);
ck_cart_items_duration: CHECK (((duration_minutes >= 1) AND (duration_minutes <= 1440)));
ck_cart_items_name: CHECK ((btrim((name)::text) <> ''::text));
ck_cart_items_time_constraint: CHECK ((((time_constraint = 'FREE'::text) AND (constraint_start IS NULL) AND (constraint_end IS NULL)) OR ((time_constraint = 'FIXED_START'::text) AND (constraint_start IS NOT NULL) AND (constraint_end IS NULL)) OR ((time_constraint = 'WINDOW'::text) AND (constraint_start IS NOT NULL) AND (constraint_end IS NOT NULL) AND ((constraint_end - constraint_start) >= make_interval(mins => (duration_minutes)::integer)))));
fk_cart_items_day: FOREIGN KEY (itinerary_day_id) REFERENCES itinerary_days(id) ON DELETE SET NULL;
fk_cart_items_place: FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE SET NULL;
fk_cart_items_trip: FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE;
pk_cart_items: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_cart_items_day ON public.cart_items USING btree (itinerary_day_id);
CREATE INDEX idx_cart_items_place ON public.cart_items USING btree (place_id);
CREATE INDEX idx_cart_items_trip ON public.cart_items USING btree (trip_id, itinerary_day_id);
```

Triggers:

```sql
CREATE TRIGGER trg_cart_items_day BEFORE INSERT OR UPDATE OF trip_id, itinerary_day_id ON public.cart_items FOR EACH ROW EXECUTE FUNCTION validate_cart_item_day();
CREATE TRIGGER trg_cart_items_updated_at BEFORE UPDATE ON public.cart_items FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## countries

Lista de referência de países (RF-04), com 250 linhas inseridas pela V5: as 249 da ISO 3166-1 e Kosovo (`XK`). `code` e `iso3` são os códigos de duas e três letras; `name` é o nome comum em inglês.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `code` | `character(2)` | Não | `—` |
| `iso3` | `character(3)` | Não | `—` |
| `name` | `character varying(60)` | Não | `—` |

Constraints:

```sql
ck_countries_code: CHECK ((code ~ '^[A-Z]{2}$'::text));
ck_countries_iso3: CHECK ((iso3 ~ '^[A-Z]{3}$'::text));
ck_countries_name: CHECK ((btrim((name)::text) <> ''::text));
pk_countries: PRIMARY KEY (code);
uq_countries_iso3: UNIQUE (iso3);
uq_countries_name: UNIQUE (name);
```

## destinations

Destinos escolhidos para viagens e paradas, em geral cidades (RF-04). As atrações ficam em `places`. `municipality` diferencia destinos homônimos da mesma região. `external_id` só é nulo em destinos manuais (`source = 'MANUAL'`), digitados pelo usuário em `created_by`.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `source` | `text` | Não | `—` |
| `external_id` | `text` | Sim | `—` |
| `name` | `text` | Não | `—` |
| `municipality` | `text` | Sim | `—` |
| `region` | `text` | Sim | `—` |
| `country_code` | `character(2)` | Não | `—` |
| `latitude` | `numeric(9,6)` | Não | `—` |
| `longitude` | `numeric(9,6)` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `created_by` | `uuid` | Sim | `—` |

Constraints:

```sql
ck_destinations_coordinates: CHECK ((((latitude >= ('-90'::integer)::numeric) AND (latitude <= (90)::numeric)) AND ((longitude >= ('-180'::integer)::numeric) AND (longitude <= (180)::numeric))));
ck_destinations_country: CHECK ((country_code ~ '^[A-Z]{2}$'::text));
ck_destinations_external_id: CHECK ((btrim(external_id) <> ''::text));
ck_destinations_manual: CHECK (((external_id IS NOT NULL) OR (source = 'MANUAL'::text)));
ck_destinations_name: CHECK ((btrim(name) <> ''::text));
ck_destinations_source: CHECK ((btrim(source) <> ''::text));
fk_destinations_country: FOREIGN KEY (country_code) REFERENCES countries(code);
fk_destinations_created_by: FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
pk_destinations: PRIMARY KEY (id);
uq_destinations_external: UNIQUE (source, external_id);
```

Índices adicionais:

```sql
CREATE INDEX idx_destinations_country ON public.destinations USING btree (country_code);
CREATE INDEX idx_destinations_created_by ON public.destinations USING btree (created_by);
```

Triggers:

```sql
CREATE TRIGGER trg_destinations_updated_at BEFORE UPDATE ON public.destinations FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## interests

Lista de referência de interesses (RF-09), inserida pela V2: `BEACHES`, `TRAILS`, `RESTAURANTS`, `CAFES`, `MUSEUMS`, `LANDMARKS` e `WINERIES`, com rótulos em português.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `code` | `character varying(30)` | Não | `—` |
| `label` | `character varying(60)` | Não | `—` |

Constraints:

```sql
ck_interests_code: CHECK (((code)::text ~ '^[A-Z_]+$'::text));
ck_interests_label: CHECK ((btrim((label)::text) <> ''::text));
pk_interests: PRIMARY KEY (code);
```

## itineraries

Cada parada da viagem (ex.: "Lisboa"), com destino opcional. O período fica dentro do período da viagem e não pode ser encurtado deixando dias de fora (trigger `validate_itinerary_period`).

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `trip_id` | `uuid` | Não | `—` |
| `name` | `character varying(120)` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `start_date` | `date` | Não | `—` |
| `end_date` | `date` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `destination_id` | `uuid` | Sim | `—` |

Constraints:

```sql
ck_itineraries_name: CHECK ((btrim((name)::text) <> ''::text));
ck_itineraries_period: CHECK ((end_date >= start_date));
fk_itineraries_destination: FOREIGN KEY (destination_id) REFERENCES destinations(id) ON DELETE SET NULL;
fk_itineraries_trip: FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE;
pk_itineraries: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_itineraries_destination ON public.itineraries USING btree (destination_id);
CREATE INDEX idx_itineraries_trip ON public.itineraries USING btree (trip_id, start_date);
```

Triggers:

```sql
CREATE TRIGGER trg_itineraries_period BEFORE INSERT OR UPDATE OF trip_id, start_date, end_date ON public.itineraries FOR EACH ROW EXECUTE FUNCTION validate_itinerary_period();
CREATE TRIGGER trg_itineraries_updated_at BEFORE UPDATE ON public.itineraries FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## itinerary_days

Um registro por data da viagem, com o horário de saída e retorno do dia (padrão 08:00–20:00, RF-13–RF-15). `day` fica dentro do período da viagem (trigger `validate_itinerary_day`). O "dia N" é calculado a partir de `trips.start_date`.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `trip_id` | `uuid` | Não | `—` |
| `day` | `date` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `departure_time` | `time without time zone` | Não | `'08:00:00'::time without time zone` |
| `return_time` | `time without time zone` | Não | `'20:00:00'::time without time zone` |

Constraints:

```sql
ck_itinerary_days_window: CHECK ((departure_time < return_time));
fk_itinerary_days_trip: FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE;
pk_itinerary_days: PRIMARY KEY (id);
uq_itinerary_days_day: UNIQUE (trip_id, day);
```

Triggers:

```sql
CREATE TRIGGER trg_itinerary_days_period BEFORE INSERT OR UPDATE OF trip_id, day ON public.itinerary_days FOR EACH ROW EXECUTE FUNCTION validate_itinerary_day();
CREATE TRIGGER trg_itinerary_days_updated_at BEFORE UPDATE ON public.itinerary_days FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## place_opening_hours

Horários de funcionamento de um local (RF-08, RF-09, RF-12). `weekday` segue a ISO 8601 (1 = segunda, igual a `java.time.DayOfWeek`). Um dia pode ter vários intervalos; `closes_at < opens_at` significa que fecha depois da meia-noite.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `place_id` | `uuid` | Não | `—` |
| `weekday` | `smallint` | Não | `—` |
| `opens_at` | `time without time zone` | Não | `—` |
| `closes_at` | `time without time zone` | Não | `—` |

Constraints:

```sql
ck_place_opening_hours_time: CHECK ((opens_at <> closes_at));
ck_place_opening_hours_weekday: CHECK (((weekday >= 1) AND (weekday <= 7)));
fk_place_opening_hours_place: FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE CASCADE;
pk_place_opening_hours: PRIMARY KEY (id);
uq_place_opening_hours: UNIQUE (place_id, weekday, opens_at);
```

## places

Catálogo de atrações e pontos de interesse, normalmente de um provedor externo (`source`, `external_id`). Os detalhes do RF-08/RF-09 (`category`, `interest_code`, `neighborhood`, `photo_url`, `estimated_duration_minutes`, `price_level` de 1 a 4) são opcionais: `NULL` significa "Não informado". `destination_id` é o destino da viagem que importou o local, quando conhecido.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `name` | `text` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `address` | `text` | Sim | `—` |
| `region` | `text` | Sim | `—` |
| `country_code` | `character(2)` | Sim | `—` |
| `latitude` | `numeric(9,6)` | Sim | `—` |
| `longitude` | `numeric(9,6)` | Sim | `—` |
| `source` | `text` | Não | `—` |
| `external_id` | `text` | Sim | `—` |
| `source_url` | `text` | Sim | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `category` | `text` | Sim | `—` |
| `interest_code` | `character varying(30)` | Sim | `—` |
| `neighborhood` | `text` | Sim | `—` |
| `photo_url` | `text` | Sim | `—` |
| `estimated_duration_minutes` | `smallint` | Sim | `—` |
| `price_level` | `smallint` | Sim | `—` |
| `destination_id` | `uuid` | Sim | `—` |

Constraints:

```sql
ck_places_coordinates: CHECK ((((latitude IS NULL) AND (longitude IS NULL)) OR ((latitude IS NOT NULL) AND (longitude IS NOT NULL) AND ((latitude >= ('-90'::integer)::numeric) AND (latitude <= (90)::numeric)) AND ((longitude >= ('-180'::integer)::numeric) AND (longitude <= (180)::numeric)))));
ck_places_country: CHECK ((country_code ~ '^[A-Z]{2}$'::text));
ck_places_estimated_duration: CHECK (((estimated_duration_minutes >= 1) AND (estimated_duration_minutes <= 1440)));
ck_places_name: CHECK ((btrim(name) <> ''::text));
ck_places_price_level: CHECK (((price_level >= 1) AND (price_level <= 4)));
ck_places_source: CHECK ((btrim(source) <> ''::text));
fk_places_destination: FOREIGN KEY (destination_id) REFERENCES destinations(id) ON DELETE SET NULL;
fk_places_interest: FOREIGN KEY (interest_code) REFERENCES interests(code) ON DELETE SET NULL;
pk_places: PRIMARY KEY (id);
uq_places_external: UNIQUE (source, external_id);
```

Índices adicionais:

```sql
CREATE INDEX idx_places_destination ON public.places USING btree (destination_id);
CREATE INDEX idx_places_interest ON public.places USING btree (interest_code);
CREATE INDEX idx_places_name ON public.places USING btree (name);
```

Triggers:

```sql
CREATE TRIGGER trg_places_updated_at BEFORE UPDATE ON public.places FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## terms_acceptances

Histórico de aceite dos Termos de Uso e da Política de Privacidade (RF-01): uma linha por usuário, documento e versão.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `user_id` | `uuid` | Não | `—` |
| `document` | `text` | Não | `—` |
| `version` | `character varying(20)` | Não | `—` |
| `accepted_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |

Constraints:

```sql
ck_terms_acceptances_document: CHECK ((document = ANY (ARRAY['TERMS_OF_USE'::text, 'PRIVACY_POLICY'::text])));
ck_terms_acceptances_version: CHECK ((btrim((version)::text) <> ''::text));
fk_terms_acceptances_user: FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
pk_terms_acceptances: PRIMARY KEY (id);
uq_terms_acceptances: UNIQUE (user_id, document, version);
```

## trip_interests

Preferências opcionais da viagem (suporte de esquema fora do escopo do Plano B). Nenhuma linha significa viagem sem preferências.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `trip_id` | `uuid` | Não | `—` |
| `interest_code` | `character varying(30)` | Não | `—` |

Constraints:

```sql
fk_trip_interests_interest: FOREIGN KEY (interest_code) REFERENCES interests(code) ON DELETE RESTRICT;
fk_trip_interests_trip: FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE;
pk_trip_interests: PRIMARY KEY (trip_id, interest_code);
```

Índices adicionais:

```sql
CREATE INDEX idx_trip_interests_interest ON public.trip_interests USING btree (interest_code);
```

## trips

Viagem de um usuário, com nome, origem opcional, período obrigatório e destino fixo opcional (`destination_id`, RF-04). As paradas e os dias ficam em `itineraries`. Encurtar o período deixando itinerários de fora é bloqueado (trigger `validate_trip_period`). Excluir um destino em uso por uma viagem também é bloqueado.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `user_id` | `uuid` | Não | `—` |
| `name` | `character varying(120)` | Não | `—` |
| `origin` | `character varying(120)` | Sim | `—` |
| `start_date` | `date` | Não | `—` |
| `end_date` | `date` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `version` | `bigint` | Não | `0` |
| `itinerary_revision` | `bigint` | Não | `0` |
| `destination_id` | `uuid` | Sim | `—` |

Constraints:

```sql
ck_trips_itinerary_revision: CHECK (itinerary_revision >= 0);
ck_trips_name: CHECK ((btrim((name)::text) <> ''::text));
ck_trips_period: CHECK ((end_date >= start_date));
fk_trips_destination: FOREIGN KEY (destination_id) REFERENCES destinations(id) ON DELETE RESTRICT;
fk_trips_user: FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
pk_trips: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_trips_destination ON public.trips USING btree (destination_id);
CREATE INDEX idx_trips_user ON public.trips USING btree (user_id, start_date DESC, id);
```

Triggers:

```sql
CREATE TRIGGER trg_trips_period BEFORE UPDATE OF start_date, end_date ON public.trips FOR EACH ROW EXECUTE FUNCTION validate_trip_period();
CREATE TRIGGER trg_trips_updated_at BEFORE UPDATE ON public.trips FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## users

Perfil do usuário, vinculado a exatamente uma identidade `auth`.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `auth_id` | `uuid` | Não | `—` |
| `username` | `character varying(50)` | Não | `—` |
| `name` | `character varying(120)` | Não | `—` |
| `email` | `character varying(254)` | Não | `—` |
| `phone` | `character varying(32)` | Sim | `—` |
| `bio` | `text` | Sim | `—` |
| `hometown` | `text` | Sim | `—` |
| `role` | `text` | Não | `'USER'::text` |
| `status` | `text` | Não | `'ACTIVE'::text` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `version` | `bigint` | Não | `0` |

Constraints:

```sql
ck_users_email: CHECK (((btrim((email)::text) <> ''::text) AND ((email)::text = btrim((email)::text))));
ck_users_name: CHECK ((btrim((name)::text) <> ''::text));
ck_users_role: CHECK ((role = ANY (ARRAY['USER'::text, 'ADMIN'::text])));
ck_users_status: CHECK ((status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])));
ck_users_username: CHECK ((btrim((username)::text) <> ''::text));
fk_users_auth: FOREIGN KEY (auth_id) REFERENCES auth(id);
pk_users: PRIMARY KEY (id);
uq_users_auth: UNIQUE (auth_id);
```

Índices adicionais:

```sql
CREATE UNIQUE INDEX uq_users_email ON public.users USING btree (lower((email)::text));
CREATE UNIQUE INDEX uq_users_username ON public.users USING btree (lower((username)::text));
```

Triggers:

```sql
CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON public.users FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```
