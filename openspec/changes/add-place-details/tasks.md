# Tasks

## 1. Detalhe do catálogo e do provedor

- [x] 1.1 Criar DTO, serviço e rota interna, reutilizando `PlaceOpeningHoursRepository`. Testar perfil ativo, UUID inválido, `404`, prioridade dos horários cadastrados, fallback estimado e campos nulos. Documentar a rota no OpenAPI e em `docs/api/`.
- [x] 1.2 Compartilhar o mapeamento de dados externos com o carrinho. Adicionar validação de origem e ID e limitar o cache de detalhe, verificando limite, expiração e falhas transitórias em testes unitários.
- [x] 1.3 Criar a rota externa. Testar catálogo prioritário, leitura sem criação de registros, retorno do mesmo `placeId` após importar, `400`/`404`/`503`. Documentar e indexar as duas rotas em `docs/api/README.md` e verificar a correspondência com o OpenAPI.

## 2. Listagem da viagem

- [x] 2.1 Estender a projeção e o DTO da listagem, verificando preservação dos campos, propriedade, ordenação e paginação em `TripPlacesApiTest` e nos testes de persistência pertinentes. Atualizar OpenAPI, página de listagem e situação, matriz e decisões aprovadas do RF-08.

## 3. Integração

- [x] 3.1 Executar `./mvnw test` e `./mvnw -Pdatabase-it verify` em `trip.share` e conferir o fluxo Feed Explorar → detalhe → inclusão no carrinho → detalhe persistido.
