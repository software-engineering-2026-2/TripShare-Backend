# Tasks

Sequência: grupo 1 → 2 → 3 → 4 → 5 → 6. Dias e atividades serão implementados em outra branch, do RF-02. Fixtures de filhos existentes servem apenas para testar integridade nesta entrega.

## 1. Preparar a entrega e registrar seu recorte

- [x] 1.1 Manter a branch `feat/create-manage-road-maps` por autorização explícita do usuário, preservando os arquivos atuais; verificar branch e alterações com `git status`, sem commit ou push automático.
- [x] 1.2 Registrar em `docs/especificacao-do-projeto.md` o recorte aprovado de viagens e itinerários e a transferência de dias/atividades ao RF-02; verificar que o RF-001 original não foi marcado integralmente concluído e que RF-02 corresponde ao RF-002 local.

## 2. Consultar viagens próprias

- [x] 2.1 Adicionar listagem paginada por proprietário e consulta individual em service/controller, com DTO de página e `TripResponse`; verificar em testes de API isolamento entre usuários, leitura após criação/edição, ordenação, páginas vazias, padrões e limite de tamanho.
- [x] 2.2 Cobrir autenticação, perfil suspenso/ausente, viagem inexistente/alheia e paginação inválida; verificar respostas `400`, `401`, `403` e `404`, sem exposição de dados alheios.
- [x] 2.3 Documentar as duas rotas em `docs/openapi.yaml` e páginas de `docs/api/trips/`, atualizar índices e convenções aplicáveis; verificar campos, exemplos e links contra os testes e preservar os cinco contratos existentes.

## 3. Criar e consultar itinerários

- [x] 3.1 Adicionar métodos de criação em `Itinerary`, repositório com consultas limitadas por viagem, DTOs, service e controller para POST e GETs; verificar criação manual sem local e recuperação individual/paginada com testes de API e persistência PostgreSQL.
- [x] 3.2 Implementar resolução de perfil/propriedade/vínculo aninhado, validações de nome/datas e local existente; verificar erros, tentativa de usar itinerário de outra viagem, permissão de ADMIN e ausência de chamada externa com testes de API.
- [x] 3.3 Validar intervalo dentro da viagem, permitir sobreposição de paradas e não gerar filhos; verificar intervalos limítrofes, `400` para dados inválidos, `409` para período fora da viagem e ausência de dias/atividades em PostgreSQL.
- [x] 3.4 Documentar as três rotas de criação/consulta em OpenAPI e páginas de `docs/api/`, com campos, ordenação, paginação e erros; verificar exemplos contra os testes e atualizar os índices.

## 4. Editar itinerários com integridade

- [x] 4.1 Implementar PATCH com composição de datas efetivas, preservação de campos ausentes/nulos, limpeza de descrição vazia e substituição de local existente; verificar leitura após alteração, `{}`, nome inválido, local inexistente e imutabilidade da viagem com testes de API.
- [x] 4.2 Bloquear período fora da viagem ou que exclua dias persistidos; mapear somente violações conhecidas de período para `409` sem alterar o envelope existente; verificar rollback e conflitos por service e triggers em PostgreSQL, incluindo corrida entre criação de itinerário e redução da viagem.
- [x] 4.3 Documentar PATCH, nulabilidade, impossibilidade de desvincular local neste contrato e conflitos em OpenAPI/página da rota; verificar consistência com os cenários da spec e com os testes.

## 5. Excluir itinerários com confirmação

- [x] 5.1 Implementar DELETE com `confirm=true`, autorização e cascata do banco; verificar `400` sem confirmação, `204` no sucesso, `404` após exclusão e recusa de recursos alheios com testes de API.
- [x] 5.2 Cobrir em PostgreSQL exclusão com dias/atividades preexistentes, preservação de outras paradas e locais, e integridade transacional; verificar as linhas remanescentes após a operação.
- [x] 5.3 Documentar exclusão, confirmação e efeitos nos filhos em OpenAPI/página da rota; verificar exemplos, ausência de corpo no `204` e índices atualizados.

## 6. Verificar o fluxo integrado

- [x] 6.1 Executar em `trip.share/` a suíte `./mvnw clean verify`; verificar o fluxo criar viagem → criar itinerário → listar/consultar → editar → excluir e a regressão dos testes de autenticação, viagens e locais.
- [x] 6.2 Executar `./mvnw verify -Pdatabase-it` com Docker disponível; verificar migrations intactas, mapeamentos, autorização, períodos, rollback e cascatas no PostgreSQL real, registrando eventuais limitações.
- [x] 6.3 Validar sintaxe, referências e exemplos do OpenAPI, links da documentação e `openspec validate complete-trip-itinerary-management --strict`; verificar diff restrito ao escopo e nenhuma API ou criação automática de dias/atividades.
