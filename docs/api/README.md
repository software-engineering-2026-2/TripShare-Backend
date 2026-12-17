# Referência das rotas

Este diretório documenta as 32 operações HTTP implementadas pelo backend: cadastro e login (`AuthController`), perfis (`UserController`), destinos (`DestinationController`), viagens (`TripController`), paradas (`ItineraryController`), roteiros diários, geração inteligente, Feed Explorar, carrinho e detalhe de locais. Comece pela página da operação para integrar, testar ou modificar uma rota. As regras descritas correspondem ao código e às migrations atuais (`V1__create_schema.sql`, `V2__model_planning_requirements.sql`, `V3__move_itinerary_days_to_trips.sql`, `V4__separate_destinations_from_places.sql` e `V5__add_countries_and_manual_destinations.sql`), nas quais a viagem tem período obrigatório, paradas e um roteiro por data.

Para entender **para que serve** cada rota no produto, consulte o RF correspondente na [especificação](../especificacao-do-projeto.md). A coluna RF abaixo usa os identificadores oficiais do Plano B (`RF-01`–`RF-05`, `RF-08`–`RF-17`).

| Método | Caminho | Finalidade | RF | Documentação | `operationId` |
| --- | --- | --- | --- | --- | --- |
| `POST` | `/auth/register` | Criar o perfil TripShare de uma conta Firebase. | RF-01 | [Cadastrar perfil](auth/register.md) | `registerUser` |
| `POST` | `/auth/login` | Confirmar o perfil ativo do token e devolvê-lo. | RF-02 | [Entrar](auth/login.md) | `login` |
| `GET` | `/users/{id}` | Consultar o perfil público (sem e-mail). | RF-03 | [Consultar perfil público](users/get-public-profile.md) | `getPublicProfile` |
| `PATCH` | `/users/me` | Editar o próprio perfil. | RF-03 | [Editar o próprio perfil](users/update-my-profile.md) | `updateMyProfile` |
| `GET` | `/destinations` | Buscar cidades pelo nome, nos destinos salvos e no provedor. | RF-04 | [Buscar destinos](destinations/search-destinations.md) | `searchDestinations` |
| `POST` | `/destinations` | Salvar o destino escolhido ou um destino manual. | RF-04 | [Salvar destino](destinations/create-destination.md) | `createDestination` |
| `GET` | `/trips` | Listar viagens próprias, com paginação. | RF-04 | [Listar viagens](trips/list-trips.md) | `listTrips` |
| `GET` | `/trips/{id}` | Consultar uma viagem própria sem incorporar coleções. | RF-04 | [Consultar viagem](trips/get-trip.md) | `getTrip` |
| `POST` | `/trips` | Criar uma viagem com nome, origem e período. | RF-04 | [Criar viagem](trips/create-trip.md) | `createTrip` |
| `PATCH` | `/trips/{id}` | Editar viagem; bloqueia períodos que deixariam paradas ou dias planejados de fora. | RF-05 | [Editar viagem](trips/update-trip.md) | `updateTrip` |
| `GET` | `/trips/{id}/delete-preview` | Consultar paradas e totais do planejamento afetado. | RF-05 | [Consultar prévia de exclusão](trips/preview-trip-deletion.md) | `previewTripDeletion` |
| `DELETE` | `/trips/{id}` | Excluir viagem e seu planejamento mediante confirmação. | RF-05 | [Excluir viagem](trips/delete-trip.md) | `deleteTrip` |
| `GET` | `/trips/{id}/explore` | Pesquisar atrações do destino e indicar as já adicionadas. | RF-09 | [Consultar Feed Explorar](trips/explore-trip.md) | `getTripExplore` |
| `GET` | `/trips/{id}/cart-items` | Listar itens não alocados (global e por dia) e o contador total. | RF-11 | [Listar itens do carrinho](trips/list-cart-items.md) | `listTripCartItems` |
| `POST` | `/trips/{id}/cart-items` | Incluir atração no carrinho ou no roteiro. | RF-10 | [Incluir atração](trips/add-cart-item.md) | `addTripCartItem` |
| `PATCH` | `/trips/{id}/cart-items/{itemId}` | Atribuir dia ou editar duração de um item do carrinho. | RF-11 | [Editar item do carrinho](trips/update-cart-item.md) | `updateTripCartItem` |
| `DELETE` | `/trips/{id}/cart-items/{itemId}` | Remover item não alocado do carrinho. | RF-11 | [Remover item do carrinho](trips/delete-cart-item.md) | `deleteTripCartItem` |
| `PUT` | `/trips/{id}/cart-items/{itemId}/time-constraint` | Definir ou substituir a restrição de horário de um item do carrinho. | RF-12 | [Definir restrição de horário](trips/update-cart-item-time-constraint.md) | `updateTripCartItemTimeConstraint` |
| `GET` | `/trips/{id}/places` | Listar os lugares do catálogo usados pelas atividades. | RF-08 | [Listar lugares](trips/list-trip-places.md) | `getTripPlaces` |
| `GET` | `/places/{placeId}` | Consultar detalhes no catálogo. | RF-08 | [Detalhar local](places/get-place.md) | `getPlace` |
| `GET` | `/places/external/{source}/{externalId}` | Consultar detalhes por referência do Feed Explorar. | RF-08 | [Detalhar local externo](places/get-external-place.md) | `getExternalPlace` |
| `POST` | `/trips/{id}/itineraries` | Criar uma parada manual, com local opcional. | RF-04 | [Criar itinerário](itineraries/create-itinerary.md) | `createItinerary` |
| `GET` | `/trips/{id}/itineraries` | Listar paradas da viagem com paginação. | RF-04 | [Listar itinerários](itineraries/list-itineraries.md) | `listItineraries` |
| `GET` | `/trips/{id}/itineraries/{itineraryId}` | Consultar uma parada vinculada à viagem. | RF-04 | [Consultar itinerário](itineraries/get-itinerary.md) | `getItinerary` |
| `PATCH` | `/trips/{id}/itineraries/{itineraryId}` | Editar parada preservando o roteiro diário. | RF-05 | [Editar itinerário](itineraries/update-itinerary.md) | `updateItinerary` |
| `DELETE` | `/trips/{id}/itineraries/{itineraryId}` | Excluir parada com `confirm=true`. | RF-05 | [Excluir itinerário](itineraries/delete-itinerary.md) | `deleteItinerary` |
| `GET` | `/trips/{id}/days` | Listar os dias da viagem e a revisão atual. | RF-14 | [Listar dias](days/list-days.md) | `listTripDays` |
| `GET` | `/trips/{id}/days/{dayId}` | Consultar o roteiro de um dia. | RF-14, RF-15, RF-16, RF-17 | [Consultar roteiro](days/get-day.md) | `getTripDay` |
| `PUT` | `/trips/{id}/days` | Salvar alterações no roteiro manual. | RF-14, RF-15 | [Salvar roteiro](days/save-days.md) | `saveTripDays` |
| `POST` | `/trips/{id}/days/{dayId}/generate` | Gerar o roteiro de um dia. | RF-13 | [Gerar dia](days/generate-day.md) | `generateTripDay` |
| `POST` | `/trips/{id}/generate` | Distribuir o carrinho global e gerar os dias afetados. | RF-13 | [Gerar viagem](trips/generate-trip.md) | `generateTripItinerary` |
| `DELETE` | `/trips/{id}/days/{dayId}/activities` | Limpar as atividades de um dia com confirmação. | RF-15 | [Limpar dia](days/clear-day.md) | `clearTripDay` |

Os itinerários representam as paradas da viagem. Cada dia pertence diretamente à viagem e tem seu próprio roteiro.


## Como consultar

- [Convenções](conventions.md): autenticação, formatos, paginação, erros compartilhados e preparação dos exemplos.
- [OpenAPI](../openapi.yaml): contrato estruturado de entradas, saídas e exemplos das 32 operações. Os `operationId` identificam as operações no contrato e não precisam coincidir com o nome do método Java.
- [Autenticação](../auth.md): fluxo Firebase + Spring Security, comum a todas as rotas.
- [Guia do banco](../database.md) e [dicionário](../database-dictionary.md): modelo `trips → itinerary_days → activities`, regras de período e cascatas. A fonte de verdade é a [migration](../../trip.share/src/main/resources/db/migration).

Os exemplos usam identificadores ilustrativos. Substitua-os por registros do seu ambiente e envie um ID token real do Firebase; os tokens simulados dos testes não autenticam na aplicação normal.

## Manutenção

Antes de alterar uma operação, leia sua página, o contrato OpenAPI e os testes vinculados. Atualize os três no mesmo PR quando houver mudança de comportamento, junto com o bloco "Situação no backend" do RF na especificação. Uma alteração apenas editorial não exige modificar testes de aplicação.

Mantenha método, caminho, RF e `operationId` consistentes entre o índice, as páginas e o OpenAPI. O OpenAPI concentra os schemas; as páginas explicam o comportamento e repetem somente os detalhes necessários à leitura da operação. As tabelas Markdown são mantidas manualmente, portanto mudanças de campos também precisam ser refletidas nelas.

Documente o comportamento implementado separadamente de limitações e propostas. Preserve os identificadores e as mensagens literais da API, mesmo quando estiverem em inglês.

## Verificação disponível

Execute a partir de `trip.share/`, com Java 17 e as dependências Maven disponíveis:

```bash
./mvnw -Dtest=AuthApiTest,UserApiTest,UserProfileApiTest,TripApiTest,TripQueryApiTest,TripServiceTest,TripPlacesApiTest,PlaceDetailsApiTest,SmartItineraryPlannerTest,PlanningPropertiesTest,ItineraryApiTest,ExploreApiTest,ExploreServiceTest,ExternalPlaceClientTest,TripCartControllerTest,TripCartServiceTest,DestinationClientTest,SearchCacheTest,PlanningApiExceptionHandlerTest,PlaceTypeTest test
./mvnw -Pdatabase-it -Dit.test=AuthPostgresIT,TripManagementPostgresIT,TripCartPostgresIT,ItineraryManagementPostgresIT,PlaceRepositoryPostgresIT,DestinationPostgresIT,DatabaseMigrationIT verify
```

O segundo comando usa Docker/Testcontainers e PostgreSQL para verificar as migrations, cascatas, triggers e transações. `TripManagementPostgresIT` cobre a geração e a consulta de dias. `DestinationPostgresIT` cobre os destinos e o fluxo de detalhe externo, inclusão no carrinho e consulta do local persistido. Os testes com H2 não substituem essa cobertura. Esses testes não validam automaticamente o OpenAPI; ao editar a documentação, verifique também a sintaxe, os `$ref`, os exemplos e os links locais.
