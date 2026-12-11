# Relatório: PIT Mutation Testing

**Projeto:** TripShare Backend  
**Módulo:** `trip.share`  
**Data da execução:** 10/12/2026  
**Branch:** `all-tests`  
**Commit base:** `244aa6d`  
**Ferramenta:** PIT 1.30.2

## 1. Objetivo

Avaliar a eficácia dos testes existentes do backend por meio de testes de mutação, identificando:

- mutantes detectados (KILLED);
- mutantes não detectados (SURVIVED);
- mutantes sem cobertura (NO_COVERAGE);
- mutantes com timeout, não viáveis ou com erro de memória;
- classes e métodos com maior fragilidade de testes;
- cenários que poderiam detectar os mutantes sobreviventes.

A análise **não** altera testes existentes, regras de negócio ou código de produção. O PIT foi configurado apenas no `pom.xml`, e os relatórios são gerados em `target/pit-reports/`.

## 2. Metodologia

1. Identificação do projeto: Maven, Java 17 de compilação, runtime Java 21, JUnit Jupiter 6.0.3 e Spring Boot 4.1.1.
2. Configuração do `pitest-maven` 1.30.2 com o plugin `pitest-junit5-plugin` 1.2.3.
3. Seleção das classes de produção e dos testes `*Test` executados pelo Surefire.
4. Execução de um *dry run* para validar a descoberta de testes e a compatibilidade com JUnit 6.
5. Execução completa do PIT com os operadores padrão (`DEFAULTS`).
6. Leitura do `mutations.xml` para contabilizar os status e gerar o resumo.
7. Análise manual dos mutantes sobreviventes e dos mutantes sem cobertura.

### 2.1 Ambiente verificado

| Item | Valor |
|---|---|
| Runtime | OpenJDK 21.0.13.1 |
| Compilação | Java 17 (`java.version=17`) |
| Maven Wrapper | 3.10.0 |
| Spring Boot | 4.1.1 |
| Framework de testes | JUnit Jupiter 6.0.3 |
| Banco dos testes | H2 (perfil de teste) |
| PIT | 1.30.2 |
| Plugin JUnit 5 | 1.2.3 |
| JaCoCo (já configurado) | 0.8.16 |

O *dry run* do PIT encontrou os 14 testes `*Test`, calculou cobertura e gerou os mutantes sem erro de compatibilidade com o JUnit 6. Os testes `*IT` (Testcontainers/PostgreSQL) não foram incluídos no PIT porque dependem de Docker, que não está disponível neste ambiente.

## 3. Configuração do PIT

Configuração adicionada em `trip.share/pom.xml`:

```xml
<plugin>
    <groupId>org.pitest</groupId>
    <artifactId>pitest-maven</artifactId>
    <version>1.30.2</version>
    <configuration>
        <targetClasses>
            <param>ufcg.software.engineering.trip.share.*</param>
        </targetClasses>
        <targetTests>
            <param>ufcg.software.engineering.trip.share.*Test</param>
        </targetTests>
        <outputFormats>
            <param>HTML</param>
            <param>XML</param>
        </outputFormats>
        <timestampedReports>false</timestampedReports>
        <threads>4</threads>
        <timeoutConstant>5000</timeoutConstant>
        <timeoutFactor>1.5</timeoutFactor>
        <failWhenNoMutations>false</failWhenNoMutations>
        <withHistory>false</withHistory>
        <jvmArgs>
            <jvmArg>-Xmx1g</jvmArg>
        </jvmArgs>
    </configuration>
    <dependencies>
        <dependency>
            <groupId>org.pitest</groupId>
            <artifactId>pitest-junit5-plugin</artifactId>
            <version>1.2.3</version>
        </dependency>
    </dependencies>
</plugin>
```

| Parâmetro | Efeito |
|---|---|
| `targetClasses` | Todas as classes de produção do pacote `ufcg.software.engineering.trip.share` e subpacotes. |
| `targetTests` | Apenas classes `*Test`, as mesmas executadas pelo Surefire. |
| `outputFormats` | Relatórios HTML e XML. |
| `timestampedReports=false` | Mantém o caminho fixo `target/pit-reports/`. |
| `threads=4` | Quatro processos de análise em paralelo (12 núcleos disponíveis). |
| `timeoutConstant=5000` / `timeoutFactor=1.5` | Limite para testes lentos ou em loop. |
| `failWhenNoMutations=false` | Evita falha do build caso o escopo não encontre mutantes. |
| Operadores | Conjunto padrão do PIT (`DEFAULTS`), incluindo `NegateConditionals`, `ConditionalsBoundary`, `Math`, `VoidMethodCall`, `ReturnVals` e `EmptyObjectReturnVals`. |

A execução não está vinculada a nenhuma phase do ciclo de vida. O PIT só roda quando invocado explicitamente; `mvn test` e `mvn verify` continuam com o comportamento anterior.

## 4. Classes analisadas

O PIT analisou o bytecode de `target/classes` e gerou mutantes em **35 classes** (34 classes de topo e a classe aninhada `ExternalPlaceData$Photo`). O projeto tem 65 classes de topo; as 30 restantes não geraram mutantes por serem interfaces de repositório, enums, records de request sem lógica (cujos métodos gerados são filtrados pelo PIT), classes de modelo sem condicionais e classes de bootstrap/propriedades (`Application`, `FirebaseProperties`, `AuthenticatedUser`).

Principais grupos cobertos:

- `service`: `TripService`, `ItineraryService`, `AuthService`, `UserService`, `ExternalPlaceClient`, `FirebaseTokenService`;
- `controller`: `TripController`, `ItineraryController`, `AuthController`, `UserController`;
- `exceptions`: `ApiExceptionHandler` e exceções de domínio;
- `dto`: `ExternalPlaceData`, `ExternalPlaceSearchQuery`, respostas de API;
- `models`: `Trip`, `Itinerary`, `Place`, `User`, `Auth`, `TimeConstraint`;
- `config` e `handlers`: `SecurityConfig`, `FirebaseConfig`, `FirebaseAuthenticationFilter`, `SecurityErrors`.

Foram executadas **14 classes de teste** (`*Test`), totalizando os mesmos **164 testes** da suíte Surefire. Os 5 testes `*IT` não foram executados pelo PIT.

## 5. Quantidade total de mutantes

| Categoria | Quantidade |
|---|---:|
| Mutantes gerados | **273** |
| KILLED | **203** |
| SURVIVED | **23** |
| NO_COVERAGE | **47** |
| TIMED_OUT | 0 |
| NON_VIABLE | 0 |
| MEMORY_ERROR | 0 |
| RUN_ERROR | 0 |

A execução completa levou aproximadamente **334 segundos** (5 min 34 s, conforme o tempo total do Maven). O cálculo de cobertura inicial levou 15 segundos; o restante foi a execução dos mutantes.

> Observação: o XML raiz traz `partial="true"`. No PIT 1.30.2 esse atributo recebe o valor de `reportCoverage` (padrão `true`), indicando que o relatório inclui mutantes sem cobertura. Ele **não** significa que a execução foi parcial ou interrompida.

## 6. Resultados por categoria

| Status | Significado | Quantidade | Percentual |
|---|---|---:|---:|
| KILLED | Teste detectou a alteração | 203 | 74,4% |
| SURVIVED | Nenhum teste detectou a alteração | 23 | 8,4% |
| NO_COVERAGE | Nenhum teste executou o código mutado | 47 | 17,2% |
| TIMED_OUT | Teste excedeu o tempo limite | 0 | 0,0% |
| NON_VIABLE | Mutante inválido/não executável | 0 | 0,0% |
| MEMORY_ERROR | Mutante causou erro de memória | 0 | 0,0% |
| RUN_ERROR | Erro de execução do mutante | 0 | 0,0% |

## 7. Mutation Score

Definição adotada:

```text
Mutation Score = KILLED / (KILLED + SURVIVED + NO_COVERAGE + TIMED_OUT)
               = 203 / (203 + 23 + 47 + 0)
               = 203 / 273
               = 74,4%
```

Categorias excluídas do denominador: `NON_VIABLE`, `MEMORY_ERROR` e `RUN_ERROR`. Nesta execução todas ficaram em zero, então o denominador válido é **273**.

Métricas complementares:

| Métrica | Cálculo | Valor |
|---|---|---:|
| Mutation Score | 203 / 273 | **74,4%** |
| Mutation Coverage | 203 / 273 | **74,4%** |
| Test Strength | 203 / (203 + 23) | **89,8%** |
| Mutantes válidos | 273 - 0 - 0 - 0 | **273** |

O **Test Strength** é mais alto que o Mutation Score porque exclui os 47 mutantes sem cobertura: entre os mutantes efetivamente executados, 89,8% foram mortos. Isso indica que, quando o código é coberto, os testes existentes são razoavelmente eficazes; o principal problema está na falta de cobertura de determinados caminhos.

## 8. Principais mutantes sobreviventes

A tabela abaixo lista os **23 mutantes SURVIVED**. Para cada um, a coluna “por que sobreviveu” descreve a lacuna observada e a coluna “cenário sugerido” indica um teste que poderia matá-lo.

| # | Classe / método / linha | Mutação | Por que sobreviveu | Cenário sugerido |
|---:|---|---|---|---|
| 1 | `TripService.listTrips` — linha 60 | `>` alterado para `>=` | Os testes usam `page=2147483647&size=101` (size limitado a 100), então o offset fica muito acima de `Integer.MAX_VALUE`; o caso exato `offset == Integer.MAX_VALUE` não é exercitado. Na resposta HTTP, o caso tem baixa observabilidade; com spy/mock do repositório, é distinguível. | Teste unitário com `page=Integer.MAX_VALUE` e `size=1`; verificar se o serviço usa o caminho de `countByUserId` (página vazia) ou `findByUserId`. |
| 2 | `ItineraryService.deleteItinerary` — linha 100 | Removida chamada `itineraryRepository.flush()` | O flush explícito não é observável porque a transação faz flush no commit; o teste de API verifica o banco depois e passa nos dois casos. Provável mutante equivalente. | Teste unitário com `ItineraryRepository` mockado e `verify(repository).flush()`. |
| 3 | `ItineraryService.getItineraries` — linha 61 | `offset < total` alterado para `<=` | Quando `offset == total`, os dois caminhos retornam conteúdo vazio; a diferença não é observável na resposta. Provável equivalente. | Só seria distinguível com spy no repositório; pode ser aceito como equivalente. |
| 4 | `ItineraryService.getItineraries` — linha 65 | `offset + pageSize >= total` alterado para `>` | Não há teste exatamente na última página (`offset + pageSize == total`) verificando `last=true`. Os testes cobrem primeira página, página intermediária e página gigante. | Criar 4 itens e consultar `page=3&size=1`; verificar `last=true`, `totalPages=4`. |
| 5 | `ItineraryService.getItineraries` — linha 59 | Multiplicação `long` substituída por divisão | Os testes usam `page=1&size=1` (onde `1*1 == 1/1`) ou `page=0`; além disso, o caso `page=2147483647&size=101` (size limitado a 100) gera offsets muito maiores que o total tanto com multiplicação quanto com divisão, então não distingue os dois. | Consultar `page=2&size=2` com mais de 4 itens e verificar conteúdo/offset. |
| 6 | `ItineraryService.updateItinerary` — linha 83 | Condicional negada | Não há teste unitário alterando **somente** `startDate` ou **somente** `endDate` com `existsDaysOutsidePeriod=true`; esse cenário está apenas no `ItineraryManagementPostgresIT`, excluído do PIT. | Mockar `existsDaysOutsidePeriod=true`; testar alteração só de início, só de fim e de ambos, esperando `DAYS_OUTSIDE_PERIOD`. |
| 7 | `ItineraryService.updateItinerary` — linha 83 | Condicional negada | Mesma lacuna do item 6: o curto-circuito de `startDate`/`endDate` não é distinguido pelos testes atuais; o caso com dias fora do período só aparece no IT. | Com `existsDaysOutsidePeriod=true`, alterar só o início e só o fim; cada caso mata a negação do respectivo lado. |
| 8 | `ApiExceptionHandler.error` — linha 94 | `status == UNAUTHORIZED` negado | Os 401 cobertos pela suíte vêm do filtro de segurança (`SecurityErrors`), que já define o header; o handler `ApiExceptionHandler.error` é exercitado com 404/400 e nenhum teste verifica a ausência do header nessas respostas. | Teste direto/MockMvc de `AuthException(UID_MISMATCH)`: header presente em 401 e ausente em 400/404. |
| 9 | `ExternalPlaceClient.buildSearchUrl` — linha 162 | Condicional negada | O teste de busca por coordenadas verifica apenas a exceção, não a URL montada; o teste de sucesso usa `near`, não `ll`. | Busca por coordenadas com sucesso; capturar a requisição e verificar `ll=lat,long` e ausência de `near`. |
| 10 | `ExternalPlaceClient.buildSearchUrl` — linha 162 | Condicional negada | Mesma lacuna do item 9: o caminho alternativo `near`/`ll` não é verificado na URL. | Testar as duas variantes (`byNear` e `byCoordinates`) e comparar a query string. |
| 11 | `ExternalPlaceClient.fetchPlaces` — linha 118 | Removida chamada `requireApiKey()` | Os testes de busca sempre usam chave não vazia; o teste de chave ausente cobre apenas `findByExternalId`. | `new ExternalPlaceClient("", ...).searchPlaces(query)` deve lançar `SOURCE_UNAVAILABLE`. |
| 12 | `ExternalPlaceClient.loadApiKey` — linha 72 | Condicional negada | Os testes de contexto criam o cliente com o caminho padrão, mas não há arquivo de chave; o fallback também não encontra recurso. Nenhum teste fornece um `ResourceLoader` com arquivo existente, então a escolha entre caminho padrão e raiz não é observada. | Mockar `ResourceLoader`: padrão ausente/raiz presente → usar raiz; padrão presente → usar padrão. |
| 13 | `ExternalPlaceClient.loadApiKey` — linha 72 | Condicional negada | Mesma lacuna do item 12: a comparação `DEFAULT_KEY_PATH.equals(keyPath)` só é exercitada com o caminho padrão; um `keyPath` customizado não é testado. | Testar as duas combinações de existência dos recursos e um `keyPath` customizado. |
| 14 | `ExternalPlaceClient.loadApiKey` — linha 75 | `!resource.exists()` negado | O caminho de sucesso (arquivo existente → leitura e `trim`, linha 79) está sem cobertura; nenhum teste fornece um recurso válido nem verifica a chave carregada. Nos cenários exercitados, a chave observada continua vazia. | Recurso existente com conteúdo (inclusive espaços) → chave carregada com `trim`; ambos ausentes → chave vazia. |
| 15 | `ExternalPlaceSearchQuery.<init>` — linha 31 | Limite `< 1` / `> 50` alterado | O limite superior 50 é exercitado via `limit=null` (valor padrão) e mata a borda superior; falta a borda inferior 1 (e 0), que distingue `< 1` de `<= 1`. | Teste parametrizado: 1 e 50 válidos; 0 e 51 lançam `IllegalArgumentException` (o caso 1 mata a borda inferior; 51 cobre a superior). |
| 16 | `ExternalPlaceSearchQuery.forDestination` — linha 46 | Condicional negada | Nenhum teste chama `forDestination` com coordenadas; o teste de coordenadas usa `byCoordinates` diretamente. O único caminho de `forDestination` exercitado é o de `near` (latitude/longitude nulos), então o ramo de coordenadas e a avaliação de `longitude != null` não são observados. | Chamar `forDestination` com ambas as coordenadas e verificar `byCoordinates`; com uma coordenada nula, verificar o fallback `near` (ou a exigência de `destinationName`). |
| 17 | `ExternalPlaceSearchQuery.normalize` — linha 75 | Retorno `null` substituído por `""` | Não há teste verificando normalização de string nula/vazia/só espaços. | `new ExternalPlaceSearchQuery("  ", ...)` deve ter `query()==null`; categorias em branco devem ser filtradas. |
| 18 | `ExternalPlaceData$Photo.url` — linha 78 | `width > 0 && height > 0` alterado | O teste usa 800×600; dimensões zero/negativas não são cobertas. | Foto com `width=0` ou `height=0` (ou negativos) deve retornar `"original"`. |
| 19 | `ExternalPlaceData$Photo.url` — linha 78 | `width > 0 && height > 0` alterado | Mesma lacuna do item 18: o limite de dimensão não é exercitado. | Testar as combinações zero/positivo, positivo/zero e negativos. |
| 20 | `Auth.create` — linha 22 | `length() > 128` alterado para `>=` | A suíte `*Test` usa UUIDs e não testa 128/129 caracteres; o `DatabaseMigrationIT` testa 129 diretamente no banco, mas não executa `Auth.create` e não entra no PIT. | Teste parametrizado: 128 caracteres válido; 129 inválido; também `null` e blank. |
| 21 | `SecurityErrors.write` — linha 16 | Removida chamada `setContentType` | Os testes do filtro verificam status e autenticação, mas não o `Content-Type` da resposta. | Usar `MockHttpServletResponse` e verificar `application/json` após `SecurityErrors.write`. |
| 22 | `SecurityConfig.filterChain` — linha 20 | Retorno substituído por `null` | O método é executado nos testes de contexto, mas nenhum teste verifica o bean `SecurityFilterChain` retornado. Um retorno nulo não é observado; não é equivalente, é uma lacuna de teste (em produção a cadeia de segurança deixaria de ser configurada). | Teste de contexto verificando que o bean `SecurityFilterChain` existe e não é nulo; se possível, exercitar uma rota protegida para confirmar a cadeia. |
| 23 | `TimeConstraint.free` — linha 41 | Retorno substituído por `null` | Nenhum teste chama `TimeConstraint.free()`. | Teste unitário: `TimeConstraint.free()` deve ter `type=FREE`, `start=null`, `end=null`. |

## 9. Mutantes sem cobertura

Os **47 mutantes NO_COVERAGE** concentram-se em caminhos de erro e em endpoints sem teste unitário:

| Classe / método | Mutantes | Lacuna observada | Cenário sugerido |
|---|---:|---|---|
| `TripService.previewDeletion` | 11 | O único teste chama o método no caso de outro dono, que lança `TRIP_FORBIDDEN` antes de calcular paginação/impacto. Não há caminho de sucesso. | Teste unitário com viagem do usuário, `countItineraries`/`findDeletionImpact` mockados; verificar `content`, `page`, `size`, `totalElements`, `totalPages`, `last` e os limites de offset. |
| `ApiExceptionHandler.integrity` | 8 | Não há teste unitário para `DataIntegrityViolationException`; parte é coberta apenas pelo `AuthPostgresIT`, que não entra no PIT. | Testes diretos com causas `ConstraintViolationException` (`uq_auth_uuid`, `uq_users_email`, etc.) e causa genérica; verificar 409 vs 500. |
| `ApiExceptionHandler.knownPeriodConflict` | 7 | O helper só é alcançado por `integrity`/`databaseUnavailable`, que não têm teste unitário. | Testar `SQLException` com `SQLState=23514` e cada mensagem esperada; verificar retorno da mensagem e `null` para outros casos. |
| `ApiExceptionHandler.lambda$knownPeriodConflict$0` | 3 | O predicado de linhas da mensagem não é exercitado. | Testar mensagens com e sem prefixo `ERROR: ` e linhas não relacionadas. |
| `ApiExceptionHandler.databaseUnavailable` | 3 | Não há teste para `DataAccessException`. | `DataAccessException` genérica → 503; com conflito de período → 409. |
| `ApiExceptionHandler.externalPlace` | 1 | Não há teste para `ExternalPlaceException(SOURCE_UNAVAILABLE)`. | Chamada direta/MockMvc esperando 503 e corpo `External place source unavailable`. |
| `ExternalPlaceSearchQuery.forDestination` | 2 | O caminho de coordenadas não é exercitado; o teste usa apenas `near`. | Chamar `forDestination` com latitude/longitude e verificar `byCoordinates`; com uma coordenada nula, verificar fallback para `near`. |
| `ExternalPlaceSearchQuery.formatNear` | 1 | O caso `region == null`/blank não é coberto. | Testar `formatNear` via `forDestination` com região nula e com região em branco. |
| `ExternalPlaceClient.fetchByExternalId` | 1 | Não há simulação de `InterruptedException`. | Mockar `HttpClient.send` para lançar `InterruptedException`; verificar `Thread.currentThread().isInterrupted()` e `SOURCE_UNAVAILABLE`. |
| `ExternalPlaceClient.fetchPlaces` | 1 | Mesma lacuna para a busca. | Simular `InterruptedException` em `searchPlaces` e verificar a interrupção do thread. |
| `ExternalPlaceClient.loadApiKey` | 1 | O caminho de leitura de um arquivo de chave existente (linha 79) não é coberto; nenhum teste fornece um recurso válido. | Mockar `ResourceLoader` com recurso existente e conteúdo (inclusive espaços) e verificar a chave com `trim`; cobrir também padrão/raiz e ambos ausentes. |
| `ExternalPlaceData$Photo.url` | 1 | O caminho `prefix == null || suffix == null` não é coberto. | Foto sem `prefix` ou sem `suffix` deve retornar `null`. |
| `TripController.deleteTrip` | 1 | Não há teste do endpoint `DELETE /trips/{id}` na suíte `*Test`; o `TripManagementPostgresIT` cobre o endpoint, mas não entra no PIT. | MockMvc com confirmação explícita e sem confirmação; verificar 204/400 e chamada ao serviço. |
| `TripController.previewDeletion` | 1 | Não há teste do endpoint de prévia de exclusão na suíte `*Test`; o `TripManagementPostgresIT` cobre a prévia, mas não entra no PIT. | MockMvc para `GET` de prévia; verificar corpo, paginação e 404/403. |
| `UserService.lambda$updateProfile$0` | 1 | O caminho `USER_NOT_FOUND` de `updateProfile` não é exercitado; os testes sempre registram o usuário antes. O lambda é o supplier da exceção, não o mapeamento de campos. | Chamar `updateProfile` com um UID autenticado sem usuário cadastrado e esperar `USER_NOT_FOUND` (404). |
| `SecurityConfig.lambda$filterChain$2` | 1 | O entry point de autenticação (401) não é executado no contexto de teste atual. | Teste de segurança sem token, verificando 401 e corpo JSON. |
| `SecurityConfig.lambda$filterChain$3` | 1 | O access denied handler (403) não é executado. | Teste com usuário autenticado sem permissão, verificando 403. |
| `FirebaseConfig.firebaseApp` | 1 | Os beans de configuração do Firebase não são exercitados nos testes. | Teste de configuração com propriedades mockadas/desabilitadas, verificando criação dos beans. |
| `FirebaseConfig.firebaseAuth` | 1 | Mesma lacuna do bean `firebaseApp`. | Teste de contexto/configuração verificando o bean `FirebaseAuth`. |

## 10. Análise da qualidade dos testes existentes

Para contextualizar, o relatório anterior de Randoop mediu a cobertura da suíte existente com JaCoCo: **88,0% de linhas** e **68,0% de ramos**. O PIT complementa essa visão, pois mede a capacidade de os testes detectarem alterações de comportamento:

| Visão | Valor |
|---|---:|
| Cobertura de linhas (JaCoCo, suíte existente) | 88,0% |
| Cobertura de ramos (JaCoCo, suíte existente) | 68,0% |
| Mutation Score (PIT) | 74,4% |
| Test Strength (PIT) | 89,8% |

A cobertura de linhas alta não garante detecção de mutantes: 47 mutantes ficaram em linhas não cobertas e 23 sobreviveram em linhas cobertas.

### 10.1 Pontos fortes

- **Controllers principais**: `AuthController`, `ItineraryController` e `UserController` ficaram com 100% dos mutantes mortos; `TripController` ficou em 71,4%, com lacunas apenas em `deleteTrip`/`previewDeletion`.
- **Entidades e modelos**: `Trip`, `Itinerary`, `Place`, `User` e `Auth` tiveram todos os mutantes mortos (exceto um limite de `Auth.create`).
- **Serviços de autenticação**: `AuthService` e `FirebaseTokenService` ficaram em 100%.
- **Filtro de autenticação**: `FirebaseAuthenticationFilter` ficou em 100%, refletindo os testes de 401/503 do filtro.
- **Test Strength de 89,8%**: quando o código é coberto, a suíte detecta a grande maioria das alterações.

### 10.2 Pontos fracos

- **Tratamento de exceções**: `ApiExceptionHandler` tem o pior resultado (20,7% de mutation score), com 22 dos 47 mutantes sem cobertura. Os testes de API cobrem respostas felizes e alguns erros, mas não exercitam diretamente os handlers de integridade, conflito de período e indisponibilidade de banco.
- **Paginação e limites**: os testes cobrem páginas comuns, mas não os limites exatos (`offset == total`, última página, `page>1` com `size>1`, `page=Integer.MAX_VALUE` com `size=1`). Isso explica vários sobreviventes em `TripService.listTrips` e `ItineraryService.getItineraries`.
- **Caminhos de erro do cliente externo**: faltam testes para busca por coordenadas com verificação da URL, chave ausente em `searchPlaces`, fallback de `loadApiKey` e interrupção de thread.
- **Validações de DTOs**: a borda inferior de `limit` (1/0) e a superior 51 não são testadas diretamente (50 já é exercitado via `null`); normalização de strings, coordenadas parciais e dimensões de foto também não.
- **Configuração e segurança**: beans de `FirebaseConfig`, `SecurityConfig.filterChain` e os handlers de 401/403 do `SecurityConfig` não são verificados diretamente.
- **Testes de integração excluídos**: os 5 `*IT` cobrem parte dos caminhos de PostgreSQL, mas dependem de Docker e não entram no PIT. Isso deixa mutantes de constraints e handlers de banco como `NO_COVERAGE`.

### 10.3 Mutantes provavelmente equivalentes

Nem todo mutante sobrevivente representa um defeito de teste. Os casos abaixo têm baixa observabilidade ou são provavelmente equivalentes:

- `ItineraryService.deleteItinerary` — remoção de `flush()`: o commit da transação faz o flush no fluxo observado.
- `ItineraryService.getItineraries` — `offset < total` vs `<=`: em `offset == total`, ambos retornam lista vazia (distinguível apenas com spy no repositório).
- `TripService.listTrips` — `>` vs `>=` no guarda de `Integer.MAX_VALUE`: o caso exato tem baixa observabilidade na resposta HTTP, mas é distinguível com spy/mock do repositório.

Esses três casos foram mantidos como sobreviventes no cálculo, mas não devem ser tratados automaticamente como bugs. Os demais sobreviventes — paginação de última página, `updateItinerary`, `ExternalPlaceClient`/`ExternalPlaceSearchQuery`, `Photo.url`, `Auth.create`, `SecurityErrors.write`, `SecurityConfig.filterChain` e `TimeConstraint.free` — são lacunas de teste, não mutantes equivalentes; `SecurityConfig.filterChain` retornando `null` é particularmente relevante e não deve ser classificado como equivalente.

## 11. Recomendações de melhoria

Prioridade alta (maior ganho de Mutation Score):

1. **Testes unitários para `ApiExceptionHandler`**: cobrir `integrity`, `knownPeriodConflict`, `databaseUnavailable` e `externalPlace`, além de verificar o header `WWW-Authenticate` no 401 e sua ausência em 400/404. Isso pode eliminar até 22 mutantes sem cobertura e o sobrevivente de `error`.
2. **Teste de sucesso de `TripService.previewDeletion`**: cobrir paginação, offset além do total, cálculo de `totalPages` e flag `last`. Isso elimina até 11 mutantes sem cobertura.
3. **Paginação de itinerários**: adicionar casos de última página exata, `page>1&size>1` e `offset == total`; cobre sobreviventes de `getItineraries`.
4. **Atualização de itinerário com dias fora do período**: testar somente início, somente fim e ambos com `existsDaysOutsidePeriod=true`.

Prioridade média:

5. **`ExternalPlaceClient`**: testar URL de coordenadas, busca sem chave, fallback de `loadApiKey` e `InterruptedException`.
6. **`ExternalPlaceSearchQuery`**: borda inferior 1/0 e superior 51 de `limit`, normalização de strings, `forDestination` com coordenadas e `formatNear`.
7. **DTOs**: `Photo.url` com dimensões zero/negativas e `prefix/suffix` nulos; `Auth.create` com 128/129 caracteres.
8. **Segurança**: `SecurityErrors.write` com `Content-Type`, `SecurityConfig.filterChain` não nulo, handlers de 401/403.

Prioridade baixa:

9. **`TimeConstraint.free`**: teste unitário simples.
10. **`FirebaseConfig`**: teste de configuração dos beans, se o time quiser cobrir wiring.
11. **ITs**: executar `./mvnw verify -Pdatabase-it` quando Docker estiver disponível; esses testes cobrem parte dos caminhos de banco, mas não são contabilizados no PIT atual.

Não foi alterado nenhum teste existente para melhorar o score. As recomendações são cenários novos, a serem implementados em tarefa separada.

## 12. Conclusão

A configuração do PIT está funcional e reproduzível. A execução terminou com `BUILD SUCCESS` e gerou **273 mutantes**, dos quais **203 foram mortos (74,4%)**, **23 sobreviveram (8,4%)** e **47 ficaram sem cobertura (17,2%)**. Não houve timeouts, mutantes não viáveis, erros de memória ou erros de execução. O atributo `partial="true"` do XML apenas indica que o relatório inclui mutantes sem cobertura; a execução não foi parcial.

O **Test Strength de 89,8%** mostra que a suíte existente é eficaz quando o código é exercitado. As principais fragilidades estão em:

- tratamento de exceções (`ApiExceptionHandler`);
- paginação e limites (`TripService`/`ItineraryService`);
- caminhos de erro do cliente externo (`ExternalPlaceClient`);
- validações de borda de DTOs;
- configuração de segurança/Firebase.

O PIT não substitui os testes existentes, mas fornece um mapa objetivo de onde a suíte precisa evoluir. Os relatórios HTML e XML permitem inspecionar cada mutante e priorizar os testes de maior impacto.

## 13. Comandos e artefatos

### 13.1 Comandos

```bash
cd trip.share

./scripts/pitest.sh tests   # apenas os 164 testes existentes
./scripts/pitest.sh pit     # executa o PIT e gera HTML/XML
./scripts/pitest.sh report  # gera target/pit-reports/summary.md
./scripts/pitest.sh all     # testes + PIT + resumo
```

Equivalente Maven direto:

```bash
./mvnw -B -ntp test-compile org.pitest:pitest-maven:mutationCoverage
```

O comando `report` relê o `mutations.xml` e atualiza o resumo comparativo em `target/pit-reports/summary.md`.

### 13.2 Artefatos

| Caminho | Conteúdo |
|---|---|
| `target/pit-reports/index.html` | Relatório HTML principal |
| `target/pit-reports/mutations.xml` | Todos os mutantes e status |
| `target/pit-reports/summary.md` | Resumo comparativo gerado a partir do XML |
| `target/pit-reports/<pacote>/index.html` | Detalhes por classe |
| `trip.share/scripts/pitest.sh` | Automação da execução |
| `trip.share/scripts/pitest_report.py` | Sumarização do XML |
| `trip.share/pom.xml` | Configuração do `pitest-maven` |
| `RELATORIO_PITEST.md` | Este relatório |

### 13.3 Arquivos modificados/criados

- `trip.share/pom.xml` — plugin `pitest-maven` 1.30.2 e `pitest-junit5-plugin` 1.2.3.
- `trip.share/scripts/pitest.sh` — comandos `tests`, `pit`, `report`, `all`.
- `trip.share/scripts/pitest_report.py` — leitura do `mutations.xml` e geração do resumo.
- `RELATORIO_PITEST.md` — relatório analítico.
- `trip.share/target/pit-reports/` — relatórios gerados (não versionados).

Nenhum teste existente, regra de negócio ou código de produção foi alterado.
