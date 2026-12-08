# Dicionário de dados — TripShare

PostgreSQL 16, migration `V1__create_schema.sql`. Gerado a partir do catálogo real; SQL versionado é a fonte de verdade.

Ver [modelo, regras e diagrama](database.md). `NULL` representa informação opcional ou desconhecida.

Índices de PK/UNIQUE não são repetidos na lista de índices adicionais. Triggers de integridade
retornam `SQLSTATE 23514`.

## activities

O que acontece em cada dia. Horários são locais ao destino; a data vem de `itinerary_days.day`. `place_id` liga a atividade a um local do catálogo, sem substituir nome e coordenadas próprios.

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `itinerary_day_id` | `uuid` | Não | `—` |
| `place_id` | `uuid` | Sim | `—` |
| `name` | `character varying(160)` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `starts_at` | `time without time zone` | Sim | `—` |
| `ends_at` | `time without time zone` | Sim | `—` |
| `latitude` | `numeric(9,6)` | Sim | `—` |
| `longitude` | `numeric(9,6)` | Sim | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |

Constraints:

```sql
ck_activities_coordinates: CHECK ((((latitude IS NULL) AND (longitude IS NULL)) OR ((latitude IS NOT NULL) AND (longitude IS NOT NULL) AND ((latitude >= ('-90'::integer)::numeric) AND (latitude <= (90)::numeric)) AND ((longitude >= ('-180'::integer)::numeric) AND (longitude <= (180)::numeric)))));
ck_activities_name: CHECK ((btrim((name)::text) <> ''::text));
ck_activities_time: CHECK (((starts_at IS NULL) OR (ends_at IS NULL) OR (ends_at > starts_at)));
fk_activities_day: FOREIGN KEY (itinerary_day_id) REFERENCES itinerary_days(id) ON DELETE CASCADE;
fk_activities_place: FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE SET NULL;
pk_activities: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_activities_day ON public.activities USING btree (itinerary_day_id, starts_at);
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

## itineraries

Cada parada da viagem (ex.: "Lisboa"). O período fica dentro do período da viagem e não pode ser encurtado deixando dias de fora (trigger `validate_itinerary_period`).

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `trip_id` | `uuid` | Não | `—` |
| `place_id` | `uuid` | Sim | `—` |
| `name` | `character varying(120)` | Não | `—` |
| `description` | `text` | Sim | `—` |
| `start_date` | `date` | Não | `—` |
| `end_date` | `date` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |

Constraints:

```sql
ck_itineraries_name: CHECK ((btrim((name)::text) <> ''::text));
ck_itineraries_period: CHECK ((end_date >= start_date));
fk_itineraries_place: FOREIGN KEY (place_id) REFERENCES places(id) ON DELETE SET NULL;
fk_itineraries_trip: FOREIGN KEY (trip_id) REFERENCES trips(id) ON DELETE CASCADE;
pk_itineraries: PRIMARY KEY (id);
```

Índices adicionais:

```sql
CREATE INDEX idx_itineraries_place ON public.itineraries USING btree (place_id);
CREATE INDEX idx_itineraries_trip ON public.itineraries USING btree (trip_id, start_date);
```

Triggers:

```sql
CREATE TRIGGER trg_itineraries_period BEFORE INSERT OR UPDATE OF trip_id, start_date, end_date ON public.itineraries FOR EACH ROW EXECUTE FUNCTION validate_itinerary_period();
CREATE TRIGGER trg_itineraries_updated_at BEFORE UPDATE ON public.itineraries FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## itinerary_days

Um registro por data do itinerário. `day` fica dentro do período do itinerário (trigger `validate_itinerary_day`).

| Coluna | Tipo | Aceita NULL | Padrão / expressão gerada |
|---|---|---|---|
| `id` | `uuid` | Não | `gen_random_uuid()` |
| `itinerary_id` | `uuid` | Não | `—` |
| `day` | `date` | Não | `—` |
| `created_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |
| `updated_at` | `timestamp with time zone` | Não | `CURRENT_TIMESTAMP` |

Constraints:

```sql
fk_itinerary_days_itinerary: FOREIGN KEY (itinerary_id) REFERENCES itineraries(id) ON DELETE CASCADE;
pk_itinerary_days: PRIMARY KEY (id);
uq_itinerary_days_day: UNIQUE (itinerary_id, day);
```

Triggers:

```sql
CREATE TRIGGER trg_itinerary_days_period BEFORE INSERT OR UPDATE OF itinerary_id, day ON public.itinerary_days FOR EACH ROW EXECUTE FUNCTION validate_itinerary_day();
CREATE TRIGGER trg_itinerary_days_updated_at BEFORE UPDATE ON public.itinerary_days FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## places

Catálogo de cidades e pontos de interesse, normalmente vindos de um provedor externo identificado por `source` e `external_id`.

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

Constraints:

```sql
ck_places_coordinates: CHECK ((((latitude IS NULL) AND (longitude IS NULL)) OR ((latitude IS NOT NULL) AND (longitude IS NOT NULL) AND ((latitude >= ('-90'::integer)::numeric) AND (latitude <= (90)::numeric)) AND ((longitude >= ('-180'::integer)::numeric) AND (longitude <= (180)::numeric)))));
ck_places_country: CHECK ((country_code ~ '^[A-Z]{2}$'::text));
ck_places_name: CHECK ((btrim(name) <> ''::text));
ck_places_source: CHECK ((btrim(source) <> ''::text));
pk_places: PRIMARY KEY (id);
uq_places_external: UNIQUE (source, external_id);
```

Índices adicionais:

```sql
CREATE INDEX idx_places_name ON public.places USING btree (name);
```

Triggers:

```sql
CREATE TRIGGER trg_places_updated_at BEFORE UPDATE ON public.places FOR EACH ROW EXECUTE FUNCTION touch_updated_at();
```

## trips

A viagem como um todo. O destino é a lista de `itineraries`. Encurtar o período deixando itinerários de fora é bloqueado (trigger `validate_trip_period`).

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

Constraints:

```sql
ck_trips_name: CHECK ((btrim((name)::text) <> ''::text));
ck_trips_period: CHECK ((end_date >= start_date));
fk_trips_user: FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
pk_trips: PRIMARY KEY (id);
```

Índices adicionais:

```sql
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
