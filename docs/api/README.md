# Referência das rotas

Este diretório documenta as doze operações de viagens e itinerários implementadas em `TripController` e `ItineraryController`. Comece pela página da operação para integrar, testar ou modificar uma rota. As regras descritas correspondem ao código e à migration atual (`V1__create_schema.sql`), na qual a viagem tem período obrigatório e suas paradas são itinerários.

| Método | Caminho | Finalidade | Documentação | `operationId` |
| --- | --- | --- | --- | --- |
| `GET` | `/trips` | Listar viagens próprias, com paginação. | [Listar viagens](trips/list-trips.md) | `listTrips` |
| `GET` | `/trips/{id}` | Consultar uma viagem própria sem incorporar coleções. | [Consultar viagem](trips/get-trip.md) | `getTrip` |
| `POST` | `/trips` | Criar uma viagem com nome, origem e período. | [Criar viagem](trips/create-trip.md) | `createTrip` |
| `PATCH` | `/trips/{id}` | Editar viagem; bloqueia períodos que deixariam itinerários de fora. | [Editar viagem](trips/update-trip.md) | `updateTrip` |
| `GET` | `/trips/{id}/delete-preview` | Consultar os itinerários afetados pela exclusão. | [Consultar prévia de exclusão](trips/preview-trip-deletion.md) | `previewTripDeletion` |
| `DELETE` | `/trips/{id}` | Excluir viagem e seu planejamento mediante confirmação. | [Excluir viagem](trips/delete-trip.md) | `deleteTrip` |
| `GET` | `/trips/{id}/places` | Listar os lugares do catálogo usados pelos itinerários e atividades. | [Listar lugares](trips/list-trip-places.md) | `getTripPlaces` |
| `POST` | `/trips/{id}/itineraries` | Criar uma parada manual, com local opcional. | [Criar itinerário](itineraries/create-itinerary.md) | `createItinerary` |
| `GET` | `/trips/{id}/itineraries` | Listar paradas da viagem com paginação. | [Listar itinerários](itineraries/list-itineraries.md) | `listItineraries` |
| `GET` | `/trips/{id}/itineraries/{itineraryId}` | Consultar uma parada vinculada à viagem. | [Consultar itinerário](itineraries/get-itinerary.md) | `getItinerary` |
| `PATCH` | `/trips/{id}/itineraries/{itineraryId}` | Editar parada preservando a viagem e os dias existentes. | [Editar itinerário](itineraries/update-itinerary.md) | `updateItinerary` |
| `DELETE` | `/trips/{id}/itineraries/{itineraryId}` | Excluir parada e seus filhos com `confirm=true`. | [Excluir itinerário](itineraries/delete-itinerary.md) | `deleteItinerary` |

## Como consultar

- [Convenções](conventions.md): autenticação, formatos, paginação, erros compartilhados e preparação dos exemplos.
- [OpenAPI](../openapi.yaml): contrato estruturado de entradas, saídas e exemplos dessas operações. Os `operationId` identificam as operações no contrato; não precisam coincidir com o nome do método Java.
- [Autenticação](../auth.md) e [README do projeto](../../README.md#api): fluxo Firebase e contratos de autenticação e perfis, fora do escopo deste catálogo de viagens.
- [Guia do banco](../database.md) e [dicionário](../database-dictionary.md): modelo `trips → itineraries → itinerary_days → activities`, regras de período e cascatas. A fonte de verdade é a [migration](../../trip.share/src/main/resources/db/migration).

Os exemplos usam identificadores ilustrativos. Substitua-os por registros do seu ambiente e envie um ID token real do Firebase; os tokens simulados dos testes não autenticam na aplicação normal.

## Manutenção

Antes de alterar uma operação, leia sua página, o contrato OpenAPI e os testes vinculados. Atualize os três no mesmo PR quando houver mudança de comportamento. Uma alteração apenas editorial não exige modificar testes de aplicação.

Mantenha método, caminho e `operationId` consistentes entre o índice e o OpenAPI. O OpenAPI concentra os schemas; as páginas explicam o comportamento e repetem somente os detalhes necessários à leitura da operação. As tabelas Markdown são mantidas manualmente, portanto mudanças de campos também precisam ser refletidas nelas.

Documente comportamento implementado separadamente de limitações e propostas. Preserve os identificadores e mensagens literais da API, mesmo quando estiverem em inglês. Requisitos da especificação inicial (`RF-001`–`RF-012`) e do documento referenciado pelo guia do banco (`RF-01`–`RF-32`) têm numerações diferentes.

## Verificação disponível

Execute a partir de `trip.share/`, com Java 17 e as dependências Maven disponíveis:

```bash
./mvnw -Dtest=TripApiTest,TripQueryApiTest,TripServiceTest,TripPlacesApiTest,ItineraryApiTest test
./mvnw -Pdatabase-it -Dit.test=TripManagementPostgresIT,ItineraryManagementPostgresIT,PlaceRepositoryPostgresIT verify
```

O segundo comando usa Docker/Testcontainers e PostgreSQL para verificar a migration, cascatas, triggers e transações. Os testes com H2 não substituem essa cobertura. Esses testes não validam automaticamente o OpenAPI; ao editar a documentação, verifique também a sintaxe, os `$ref`, os exemplos e os links locais.
