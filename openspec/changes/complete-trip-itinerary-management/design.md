# Design

## Context

Ver a motivação em `proposal.md` e os contratos nas duas specs desta mudança. O modelo atual já contém `Trip`, `Itinerary`, `ItineraryDay`, `Activity` e `Place`, mas apenas `Trip` tem operações de gerenciamento expostas. `Itinerary` possui mapeamento e getters, sem métodos de criação ou edição. `TripRepository` já consulta itinerários para validar períodos e mostrar impacto de exclusão.

A migration V1 garante períodos inclusivos, permite sobreposição entre paradas e exclui filhos por cascata. `ApiExceptionHandler` preserva um envelope `{status, message}` e tem resposta específica para conflitos de período da viagem. As novas operações seguirão essas convenções, sem migrar erros existentes.

A mudança OpenSpec anterior de locais descreve o modelo antigo com `destinations`; seu planejamento está desatualizado em relação ao código e à documentação atual. Esta proposta usa o modelo atual `trips → itineraries`, sem alterar os artefatos anteriores.

## Goals / Non-Goals

**Goals:** consultas limitadas no banco, operações transacionais e autorização consistente por viagem; manutenção da estrutura em camadas existente.

**Non-Goals:** criação automática de dias, CRUD de dias/atividades, alteração do schema, grafo completo numa única resposta, importação do Foursquare ou novo mecanismo de concorrência/idempotência.

## Decisions

1. **Recursos separados e aninhados.** Adicionar sete operações:

   | Método | Caminho | Resposta |
   | --- | --- | --- |
   | GET | `/trips` | Página de viagens próprias |
   | GET | `/trips/{id}` | Dados da viagem |
   | POST | `/trips/{id}/itineraries` | Itinerário criado, `201` |
   | GET | `/trips/{id}/itineraries` | Página de itinerários |
   | GET | `/trips/{id}/itineraries/{itineraryId}` | Dados do itinerário |
   | PATCH | `/trips/{id}/itineraries/{itineraryId}` | Itinerário atualizado |
   | DELETE | `/trips/{id}/itineraries/{itineraryId}?confirm=true` | Sem corpo, `204` |

   Consultar a viagem e sua coleção em chamadas separadas evita respostas com crescimento ilimitado. Não criar uma rota independente `/itineraries`, pois a viagem define autorização e período.

2. **DTOs explícitos e paginação existente.** Reutilizar os campos de `TripResponse`; criar resposta de itinerário com `id`, `tripId`, `name`, `description`, `placeId`, `startDate`, `endDate`. Envelopes seguem `TripPlacesResponse`; nenhuma entidade JPA será serializada. Não introduzir abstração genérica de paginação somente para este trabalho.

3. **Persistência mínima.** Adicionar consulta paginada por proprietário em `TripRepository` e `ItineraryRepository` para consultas por viagem e ID, paginação e verificação de dias fora do novo período. Adicionar métodos de criação/edição em `Itinerary`, sem coleções bidirecionais nem reparentamento. Criar service e controller próprios de itinerários; manter regras fora dos controllers. Compartilhar a resolução de proprietário somente se necessário para evitar duplicar as verificações existentes, sem framework de permissões.

4. **PATCH compatível com as convenções locais.** Campos ausentes ou nulos preservam o valor; `{}` é aceito. Nome aparado, obrigatório na criação, não vazio, até 120 caracteres antes do trim. Descrição aparada; vazia vira nula. `placeId` não nulo substitui o vínculo, validando o catálogo. Remover o vínculo não faz parte deste contrato inicial: não introduzir sentinelas ou flags adicionais. Origem e datas das viagens mantêm o comportamento existente.

5. **Períodos validados antes de escrever.** Validar datas finais efetivas no PATCH; retornar `400` para intervalo invertido e `409` para conflito com viagem ou dias existentes. Não truncar datas nem remover filhos silenciosamente. Manter triggers como garantia final, incluindo corridas concorrentes: mapear somente constraints/triggers de período conhecidos para `409`; outros erros conservam o tratamento existente. Confirmar esse comportamento em PostgreSQL real, incluindo inserção concorrente de itinerário versus redução do período da viagem.

6. **Autorização na cadeia correta.** Resolver perfil ativo e viagem, verificar proprietário e depois buscar itinerário por `id` e `tripId`. Isso preserva `403` para viagem alheia e `404` para itinerário incompatível com a viagem autorizada. O fato de um usuário ter papel ADMIN não altera essa regra.

7. **Exclusão explícita e atômica.** Adotar o mesmo `confirm=true` literal de viagens; aproveitar cascatas existentes, sem implementar remoção de filhos na aplicação. Uma nova prévia de exclusão de itinerário não será criada nesta entrega. A documentação precisa explicar a remoção de filhos existentes, mesmo sem endpoints para criá-los.

## Risks / Trade-offs

- [Dias e atividades dependem de uma entrega própria] → Esta entrega cobre o gerenciamento de viagens e paradas (RF-04 e RF-05). A montagem manual e o gerenciamento de atividades ficam no RF-12 e no RF-13, respectivamente.
- [H2 não executa os triggers PostgreSQL] → Cobrir período, rollback e cascatas com Testcontainers, além dos testes de API.
- [Atualizações concorrentes de itinerários não possuem versionamento próprio] → Manter a semântica atual, sem prometer detecção de toda edição concorrente; testar a integridade dos períodos no PostgreSQL.
- [Locais existentes podem não cobrir todas as paradas] → Permitir criação manual com nome e `placeId` nulo, sem depender de rede.
- [Branch atual diverge da convenção `US<N>`] → O usuário autorizou explicitamente manter `feat/create-manage-road-maps` nesta entrega.

## Migration Plan

Sem migration prevista: tabelas, FKs, índices e triggers necessários já existem. Implementar incrementalmente consultas de viagem, itinerários e validações; atualizar documentação junto das respectivas rotas. Executar a suíte padrão e a integração PostgreSQL antes da entrega. Reverter a aplicação não exige alteração de banco; itinerários criados permanecem persistidos.
