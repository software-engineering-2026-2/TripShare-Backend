# Design

## Context

`TripService` e `PlaceResponse` entregam a listagem resumida. `ExternalPlaceClient` já atende o carrinho, `PlaceRepository` localiza pelo par externo e `PlaceOpeningHoursRepository` já ordena horários para o RF-12. A V2 comporta os dados. O delta descreve a proposta para revisão.

## Goals / Non-Goals

**Objetivos.** Reutilizar autenticação de perfil ativo, consultas ao catálogo e o cliente externo. Preservar identidade e nulabilidade de todos os dados.

**Fora do escopo.** Exibição do mapa, importação de lugares durante a leitura e compra de acesso a campos adicionais.

## Decisions

- Introduzir `PlaceController`, `PlaceDetailService` e `PlaceDetailResponse`. A rota interna consulta por UUID. A externa valida origem e ID, consulta `findBySourceAndExternalId` e só recorre ao Foursquare quando faltar registro. Compartilhar o mapeamento de campos do provedor com `TripCartService`, preservando as regras de importação desse serviço.
- Reutilizar `PlaceOpeningHoursRepository` e os padrões existentes de `PlaceType`, com a origem estimada explícita. Preservar horários reais como autoridade para alertas de funcionamento. Evitar uma consulta de horários por registro na listagem.
- Limitar e expirar o cache de detalhe em `ExternalPlaceClient` antes de expor IDs escolhidos pelo usuário. Manter duração de cache finita para respostas de ausência e propagar indisponibilidade sem armazená-la como ausência.
- A proposta adota D5 e D6 do plano para revisão. Usa os campos disponíveis no acesso atual ao Foursquare e duração apenas quando conhecida. Propõe registrar nível de preço de 1 a 4 como indicador, sem atribuir valor monetário a ele. A equipe precisa confirmar essa interpretação de Q-08 e se aceita horários por tipo como estimativa explícita.

## Risks / Trade-offs

- O catálogo pode ter dados parciais. Indicar lacunas no próprio retorno e manter `source_url` fora da resposta, pois o link de API atual não é uma página pública.
- A listagem antiga de OpenSpec descreve lugares associados ao destino. A referência de compatibilidade é o comportamento executado hoje, que lista locais usados nas atividades da viagem.
- Caso o fornecedor rejeite a consulta ou falhe, distinguir erro do provedor de local inexistente e preservar o contrato do carrinho.

## Migration Plan

Deploy somente da aplicação. A reversão restaura as rotas e os DTOs anteriores, sem alteração no esquema.
