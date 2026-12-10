# Relatório de Análise Estática — PMD e SpotBugs

**Projeto:** TripShare-Backend
**Data da execução:** 10/12/2026
**Escopo:** código Java de produção em `trip.share/src/main/java`

> Este relatório apresenta exclusivamente os resultados das análises estáticas do PMD e do SpotBugs. Nenhum código-fonte foi alterado.

---

## 1. Escopo e versões

| Item | Valor |
| --- | --- |
| Projeto | `TripShare-Backend` |
| Módulo analisado | `trip.share` |
| Código analisado | 65 arquivos Java de produção |
| Java de compilação | 17 |
| PMD | 7.17.0 |
| CPD (PMD) | 7.17.0 |
| SpotBugs | 4.10.5 |

## 2. Configuração das análises

### 2.1 PMD

- `targetJdk=17`.
- Código de produção apenas (`includeTests=false`).
- Rulesets executados:
  - `category/java/bestpractices.xml`
  - `category/java/codestyle.xml`
  - `category/java/design.xml`
  - `category/java/errorprone.xml`
  - `category/java/multithreading.xml`
  - `category/java/performance.xml`
  - `category/java/security.xml`
- CPD executado com o mínimo padrão de 100 tokens.

### 2.2 SpotBugs

- `effort=Max`.
- `threshold=Low`.
- Análise do bytecode de produção em `target/classes` (`includeTests=false`).
- Saída XML e HTML.

### 2.3 Escalas de prioridade

- **PMD:** prioridade 1 é a mais alta e 5 a mais baixa.
- **SpotBugs:** prioridade 1 é alta, 2 é média e 3 é baixa.
- A coluna **Gravidade** deste relatório é uma interpretação dos achados no contexto do projeto, não a prioridade bruta da ferramenta.

## 3. Resultado do PMD

### 3.1 Resumo

| Métrica | Resultado |
| --- | --- |
| Violações | **432** |
| Regras distintas | 27 |
| Arquivos com violações | 44 |
| Prioridade 1 | 0 |
| Prioridade 2 | 0 |
| Prioridade 3 | 428 |
| Prioridade 4 | 4 |
| CPD | **0** duplicações acima de 100 tokens |

As violações se concentram em regras de estilo (`MethodArgumentCouldBeFinal`, `LocalVariableCouldBeFinal`, `ShortVariable`) e em sugestões de design. Não há violações de prioridade 1 ou 2.

### 3.2 Violações por regra

| Regra | Prioridade | Qtd. | Gravidade | Descrição |
| --- | --- | ---: | --- | --- |
| `MethodArgumentCouldBeFinal` | 3 | 240 | Baixo | Parâmetro nunca reatribuído que poderia ser `final`. |
| `LocalVariableCouldBeFinal` | 3 | 71 | Baixo | Variável local nunca reatribuída que poderia ser `final`. |
| `ShortVariable` | 3 | 31 | Baixo | Nome de variável/parâmetro muito curto. |
| `LawOfDemeter` | 3 | 20 | Baixo | Encadeamento de getters entre objetos. |
| `OnlyOneReturn` | 3 | 12 | Baixo | Método com mais de um ponto de retorno. |
| `LongVariable` | 3 | 10 | Baixo | Nome de variável/parâmetro longo. |
| `ImmutableField` | 3 | 7 | Baixo | Campo que poderia ser `final`. |
| `MissingSerialVersionUID` | 3 | 5 | Baixo | Classe `Serializable` sem `serialVersionUID`. |
| `UseExplicitTypes` | 3 | 5 | Baixo | Uso de `var` em vez de tipo explícito. |
| `AvoidFieldNameMatchingMethodName` | 3 | 4 | Baixo | Campo com o mesmo nome de um método. |
| `AtLeastOneConstructor` | 3 | 3 | Baixo | Classe sem construtor declarado. |
| `ShortClassName` | 4 | 3 | Baixo | Nome de classe muito curto. |
| `UseObjectForClearerAPI` | 3 | 3 | Baixo | Muitos argumentos `String`; sugere objeto. |
| `AvoidDuplicateLiterals` | 3 | 2 | Baixo | Literal repetido no mesmo arquivo. |
| `AvoidLiteralsInIfCondition` | 3 | 2 | Baixo | Número mágico em condição `if`. |
| `DoNotUseThreads` | 3 | 2 | Baixo | Uso de `Thread` em aplicação web. |
| `TooManyStaticImports` | 3 | 2 | Baixo | Excesso de `static imports`. |
| `CallSuperInConstructor` | 3 | 1 | Baixo | Construtor sem chamada explícita a `super()`. |
| `ControlStatementBraces` | 3 | 1 | Baixo | Comando de controle sem chaves. |
| `CouplingBetweenObjects` | 3 | 1 | **Médio** | Acoplamento acima do limite. |
| `CyclomaticComplexity` | 3 | 1 | **Médio** | Complexidade ciclomática acima do limite. |
| `PreserveStackTrace` | 3 | 1 | **Médio** | Exceção relançada sem preservar a causa. |
| `SignatureDeclareThrowsException` | 3 | 1 | Baixo | Método declara `throws Exception`. |
| `TooManyFields` | 3 | 1 | **Médio** | Classe com muitos campos. |
| `TooManyMethods` | 3 | 1 | **Médio** | Classe com muitos métodos. |
| `UnnecessaryFullyQualifiedName` | 4 | 1 | Baixo | Nome totalmente qualificado desnecessário. |
| `UseUtilityClass` | 3 | 1 | Baixo | Classe só com métodos estáticos sem construtor privado. |

### 3.3 CPD

O CPD não encontrou blocos duplicados acima de 100 tokens. Portanto, não há ocorrência de código duplicado a classificar.

## 4. Resultado do SpotBugs

### 4.1 Resumo

| Métrica | Resultado |
| --- | --- |
| Instâncias | **27** |
| Prioridade 1 | 0 |
| Prioridade 2 | 25 |
| Prioridade 3 | 2 |
| Categorias | `MALICIOUS_CODE` (23), `BAD_PRACTICE` (4) |

O SpotBugs não encontrou problemas de nulidade, concorrência, comparação ou vazamento de recursos. As 27 instâncias são de exposição de representação interna, construtores que lançam exceção e um campo não serializável.

### 4.2 Instâncias por tipo

| Tipo | Qtd. | Prioridade | Gravidade | Avaliação |
| --- | ---: | --- | --- | --- |
| `EI_EXPOSE_REP2` | 13 | 2 | Baixo | Referência mutável armazenada em construtor; majoritariamente falso positivo em injeção de dependência. |
| `EI_EXPOSE_REP` | 10 | 2 | Baixo | `record`/DTO retorna lista mutável; risco baixo para DTOs de resposta. |
| `CT_CONSTRUCTOR_THROW` | 2 | 2 | Baixo | Construtor pode lançar exceção; preocupação teórica com ataque de finalizer. |
| `THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION` | 1 | 3 | Baixo | `throws Exception` exigido pela API do Spring Security; falso positivo. |
| `SE_BAD_FIELD` | 1 | 3 | Baixo | Exceção `Serializable` com campo não serializável; só relevante se serialização Java for usada. |

### 4.3 Todas as instâncias

| # | Classe | Linha | Tipo | Gravidade | Classificação |
| ---: | --- | ---: | --- | --- | --- |
| 1 | `config.SecurityConfig` | 16 | `THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION` | Baixo | Falso positivo |
| 2 | `controller.ItineraryController` | 26 | `EI_EXPOSE_REP2` | Baixo | Falso positivo (injeção de dependência) |
| 3 | `controller.TripController` | 27 | `EI_EXPOSE_REP2` | Baixo | Falso positivo (injeção de dependência) |
| 4 | `dto.ExternalPlaceData` | 8 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 5 | `dto.ExternalPlaceData` | 8 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 6 | `dto.ExternalPlaceData` | 8 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 7 | `dto.ExternalPlaceData` | 8 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 8 | `dto.ExternalPlaceData$Hours` | 51 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 9 | `dto.ExternalPlaceData$Hours` | 51 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 10 | `dto.ExternalPlaceData$Location` | 32 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 11 | `dto.ExternalPlaceData$Location` | 32 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 12 | `dto.ExternalPlaceSearchQuery` | 7 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 13 | `dto.ItinerariesResponse` | 5 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 14 | `dto.ItinerariesResponse` | 5 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 15 | `dto.PeriodConflictResponse` | 5 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 16 | `dto.PeriodConflictResponse` | 5 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 17 | `dto.TripDeletePreview` | 7 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 18 | `dto.TripDeletePreview` | 7 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 19 | `dto.TripPlacesResponse` | 6 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 20 | `dto.TripPlacesResponse` | 6 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 21 | `dto.TripsResponse` | 6 | `EI_EXPOSE_REP` | Baixo | Risco baixo (DTO) |
| 22 | `dto.TripsResponse` | 6 | `EI_EXPOSE_REP2` | Baixo | Risco baixo (DTO) |
| 23 | `exceptions.TripPeriodConflictException` | 11 | `SE_BAD_FIELD` | Baixo | Problema real latente |
| 24 | `handlers.FirebaseAuthenticationFilter` | 22 | `EI_EXPOSE_REP2` | Baixo | Falso positivo (injeção de dependência) |
| 25 | `service.ExternalPlaceClient` | 45 | `CT_CONSTRUCTOR_THROW` | Baixo | Problema real de baixo risco |
| 26 | `service.ExternalPlaceClient` | 45 | `CT_CONSTRUCTOR_THROW` | Baixo | Problema real de baixo risco |
| 27 | `service.FirebaseTokenService` | 16 | `EI_EXPOSE_REP2` | Baixo | Falso positivo (injeção de dependência) |

## 5. Problemas encontrados e classificações

### 5.1 Crítico

Nenhum problema crítico identificado.

### 5.2 Alto

Nenhum problema de gravidade alta confirmado.

### 5.3 Médio

1. **Perda de stack trace ao converter falha do Firebase** — `src/main/java/ufcg/software/engineering/trip/share/service/FirebaseTokenService.java:28`
   - Regra: PMD `PreserveStackTrace`.
   - Descrição: o `BadCredentialsException` é criado sem `exception` como causa.
   - Consequência: logs e depuração perdem a origem real da falha de validação do token.
   - Sugestão: `throw new BadCredentialsException("Invalid Firebase token", exception);` (a mensagem pública continua genérica).

2. **Complexidade ciclomática elevada em `fetchPlaces`** — `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java:117`
   - Regra: PMD `CyclomaticComplexity` (complexidade 13; limite padrão 10).
   - Descrição: o método concentra chamada HTTP, validação de status, parsing, cache e tratamento de exceções.
   - Consequência: maior custo de manutenção e risco de regressão ao alterar o fluxo.
   - Sugestão: extrair helpers para parsing/cache e manter o método focado no fluxo principal.

3. **Acoplamento e excesso de métodos em `TripService`** — `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java:1` e `:30`
   - Regras: PMD `CouplingBetweenObjects` (21; limite 20) e `TooManyMethods`.
   - Descrição: o serviço acumula operações de viagem, lugares e validações.
   - Consequência: classe mais difícil de testar e evoluir; maior impacto de mudanças.
   - Sugestão: separar responsabilidades (por exemplo, consulta de lugares em serviço próprio) sem alterar o contrato da API.

4. **Excesso de campos em `Place`** — `src/main/java/ufcg/software/engineering/trip/share/models/Place.java:23`
   - Regra: PMD `TooManyFields`.
   - Descrição: entidade JPA com muitos campos de localização e metadados.
   - Consequência: manutenção mais custosa e mapeamentos longos.
   - Sugestão: avaliar `@Embeddable` para agrupar endereço/coordenadas, preservando o esquema atual.

### 5.4 Baixo

1. **Nomes de variáveis/parâmetros curtos ou longos** — 31 `ShortVariable` e 10 `LongVariable`.
   - Consequência: legibilidade.
   - Sugestão: padronizar nomes conforme o domínio; não é defeito funcional.

2. **Parâmetros e variáveis locais que poderiam ser `final`** — 240 `MethodArgumentCouldBeFinal` e 71 `LocalVariableCouldBeFinal`.
   - Consequência: apenas consistência de estilo; não há risco em tempo de execução.
   - Sugestão: decidir uma convenção de equipe para `final` em parâmetros/locais.

3. **Lei de Demeter** — 20 ocorrências em DTOs/serviços (`ItineraryResponse:19/22`, `TripResponse:22`, `UserResponse:17`, `AuthService:32`, `ItineraryService:80/81/106/111`, `TripService:74/75/127/137`, `UserService:29/42`, `ExternalPlaceClient:78`).
   - Consequência: acoplamento a detalhes internos de entidades.
   - Sugestão: expor métodos de domínio quando o encadeamento representar uma regra, sem refatoração ampla agora.

4. **Múltiplos pontos de retorno** — 12 `OnlyOneReturn` em `ExternalPlaceData`, `ExternalPlaceSearchQuery`, `ApiExceptionHandler`, `FirebaseAuthenticationFilter` e `ExternalPlaceClient`.
   - Consequência: estilo; retornos antecipados costumam ser aceitos e legíveis.
   - Sugestão: manter, salvo se o time adotar a regra como padrão.

5. **Campos que poderiam ser `final`** — 7 `ImmutableField` em entidades JPA (`Activity:59`, `CartItem:49`, `ItineraryDay:38/42`, `Trip:44`, `User:47/51`).
   - Consequência: falso positivo provável: o Hibernate precisa mutar esses campos.
   - Sugestão: não tornar `final`; documentar a exceção se a regra for mantida.

6. **`serialVersionUID` ausente** — 5 ocorrências nas exceções (`AuthException:3`, `ExternalPlaceException:3`, `ItineraryException:3`, `TripException:3`, `TripPeriodConflictException:7`).
   - Consequência: baixa, pois a serialização Java não é usada pela API.
   - Sugestão: adicionar `serialVersionUID` para robustez ou suprimir com justificativa.

7. **Números mágicos em condições** — `SecurityErrors.java:17` (`401`) e `ExternalPlaceClient.java:124` (`200`).
   - Consequência: legibilidade e consistência.
   - Sugestão: constantes nomeadas (`HTTP_UNAUTHORIZED`, `HTTP_OK`).

8. **Chaves ausentes em `if`** — `ApiExceptionHandler.java:94`.
   - Consequência: estilo e risco de erro em manutenção futura.
   - Sugestão: adicionar chaves.

9. **Nome totalmente qualificado desnecessário** — `ApiExceptionHandler.java:83` (`java.util.Set` já importado).
   - Consequência: legibilidade.
   - Sugestão: usar `Set` diretamente.

10. **Literal repetido** — `"text"` em `Place.java:28` (10 vezes) e `User.java:39` (4 vezes), usado em `columnDefinition`.
    - Consequência: duplicação de configuração JPA.
    - Sugestão: constante `TEXT_COLUMN` compartilhada, se compatível com as anotações.

11. **`AvoidFieldNameMatchingMethodName`** — `reason` nas exceções (`AuthException:6`, `ExternalPlaceException:6`, `ItineraryException:13`, `TripException:12`).
    - Consequência: falso positivo; o método `reason()` é o acessor do campo.
    - Sugestão: nenhuma ação necessária.

12. **`AtLeastOneConstructor`** — `FirebaseConfig:17`, `SecurityConfig:16`, `ApiExceptionHandler:16`.
    - Consequência: falso positivo para beans Spring, que não precisam de construtor explícito.
    - Sugestão: nenhuma ação necessária.

13. **`CallSuperInConstructor`** — `FirebaseAuthenticationFilter:22`.
    - Consequência: falso positivo; `OncePerRequestFilter` não exige `super()` explícito.
    - Sugestão: nenhuma ação necessária.

14. **`DoNotUseThreads`** — `ExternalPlaceClient.java:110` e `:139`.
    - Consequência: falso positivo; o código apenas chama `Thread.currentThread().interrupt()` no tratamento de `InterruptedException`, prática correta.
    - Sugestão: nenhuma ação necessária.

15. **`UseExplicitTypes`** — 5 ocorrências (`FirebaseConfig:20/21`, `ApiExceptionHandler:93`, `FirebaseAuthenticationFilter:46`, `FirebaseTokenService:25`).
    - Consequência: falso positivo de estilo; o projeto usa `var` de forma consistente.
    - Sugestão: manter.

16. **`UseUtilityClass`** — `Application.java:7`.
    - Consequência: falso positivo; classe de bootstrap do Spring Boot.
    - Sugestão: manter.

17. **`SignatureDeclareThrowsException`** — `SecurityConfig.java:19`.
    - Consequência: falso positivo; `HttpSecurity.build()` declara `throws Exception`.
    - Sugestão: manter (ou suprimir com justificativa).

18. **`ShortClassName`** — `Auth`, `Trip`, `User`.
    - Consequência: falso positivo; nomes do domínio são claros no contexto.
    - Sugestão: manter.

19. **`UseObjectForClearerAPI`** — `ExternalPlaceSearchQuery:37`, `User:65`, `User:78`.
    - Consequência: sugestão de design para construtores com muitos `String`.
    - Sugestão: avaliar apenas se esses construtores crescerem.

20. **`TooManyStaticImports`** — `ItineraryService:1` e `TripService:1`.
    - Consequência: estilo; imports estáticos usados para constantes/utilitários.
    - Sugestão: manter se a legibilidade local estiver boa.

## 6. Falsos positivos identificados

| Ferramenta / regra | Ocorrências | Justificativa |
| --- | ---: | --- |
| PMD `ImmutableField` | 7 | Entidades JPA precisam de campos mutáveis para o Hibernate. |
| PMD `AtLeastOneConstructor` | 3 | Beans Spring (`@Configuration`, `@RestControllerAdvice`) não exigem construtor explícito. |
| PMD `CallSuperInConstructor` | 1 | `OncePerRequestFilter` não requer `super()` explícito. |
| PMD `DoNotUseThreads` | 2 | Apenas restaura o interrupt do thread atual; não cria threads. |
| PMD `UseExplicitTypes` | 5 | Uso deliberado de `var`, padrão do projeto. |
| PMD `SignatureDeclareThrowsException` | 1 | `HttpSecurity.build()` declara `throws Exception`. |
| PMD `UseUtilityClass` | 1 | Classe `Application` é o bootstrap do Spring Boot. |
| PMD `ShortClassName` | 3 | `Auth`, `Trip` e `User` são nomes de domínio adequados. |
| PMD `AvoidFieldNameMatchingMethodName` | 4 | Campo + acessor `reason()`; não há conflito real. |
| SpotBugs `EI_EXPOSE_REP2` (DI) | 4 | Serviços/controllers recebem beans gerenciados pelo Spring; não são entrada externa mutável. |
| SpotBugs `THROWS_METHOD_THROWS_CLAUSE_BASIC_EXCEPTION` | 1 | Assinatura exigida pela API do Spring Security. |
| SpotBugs `CT_CONSTRUCTOR_THROW` | 2 | Não há `finalize()`; o risco de ataque de finalizer é teórico. |
| SpotBugs `EI_EXPOSE_REP` (records) | 10 | DTOs de resposta; expõem listas, mas não estado compartilhado crítico. |

**Total de falsos positivos prováveis:** 44 ocorrências.

## 7. Sugestões de melhorias

1. Preservar a causa em `FirebaseTokenService.validate` para não perder o stack trace.
2. Reduzir a complexidade de `ExternalPlaceClient.fetchPlaces` com métodos auxiliares.
3. Separar responsabilidades de `TripService` (viagens x lugares) para reduzir acoplamento e número de métodos.
4. Avaliar `@Embeddable` para agrupar campos de endereço/coordenadas em `Place`.
5. Extrair constantes para `401`, `200` e `"text"`.
6. Adicionar chaves no `if` de `ApiExceptionHandler:94` e remover o qualificador `java.util` da linha 83.
7. Adicionar `serialVersionUID` nas exceções e tornar `ItineraryConflict` serializável ou o campo `transient`, caso a serialização Java venha a ser usada.
8. Se listas em DTOs precisarem de imutabilidade defensiva, usar `List.copyOf` em construtores compactos dos `record`s.
9. Definir uma convenção de equipe para `final` em parâmetros/locais, pois essas duas regras respondem por 311 das 432 violações.
10. Configurar ou remover conscientemente a regra `LoosePackageCoupling`: o PMD a descartou por falta de lista de pacotes, então ela não foi avaliada.
11. Considerar, em uma etapa futura, metas `pmd:check` e `spotbugs:check` com limites acordados para transformar a análise em gate de qualidade.

## 8. Limitações da análise

- O PMD emitiu o aviso `Removed misconfigured rule: LoosePackageCoupling` porque a regra exige uma lista explícita de pacotes; ela não foi avaliada.
- O SpotBugs analisou apenas o código de produção (`includeTests` padrão `false`).
- O runtime utilizado foi Java 21, mas o projeto compila com `target=17`; a análise PMD usou `targetJdk=17`.
- Os resultados refletem exclusivamente o código presente no momento da execução; nenhum código foi corrigido após a análise.

## Apêndice A — Todas as ocorrências do PMD

> Caminhos relativos a `trip.share/`. Cada linha abaixo corresponde a uma ocorrência registrada em `target/pmd.xml`. As descrições, consequências e sugestões por regra estão na seção 5.

### MethodArgumentCouldBeFinal (240) — prioridade 3

| Arquivo | Linhas |
| --- | --- |
| `src/main/java/ufcg/software/engineering/trip/share/Application.java` | 9 |
| `src/main/java/ufcg/software/engineering/trip/share/config/FirebaseConfig.java` | 19, 27 |
| `src/main/java/ufcg/software/engineering/trip/share/config/SecurityConfig.java` | 18 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/AuthController.java` | 16, 21, 22, 28, 29 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java` | 26, 32, 33, 34, 39, 40, 41, 42, 47, 48, 53, 54, 55, 61, 62, 63 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java` | 27, 32, 33, 34, 39, 40, 46, 47, 52, 53, 54, 59, 60, 61, 62, 68, 69, 76, 77, 78, 79 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/UserController.java` | 18, 23, 28, 29 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 38, 39, 40, 41, 42, 43, 44, 45, 57, 62, 66, 73 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java` | 16 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripPlacesResponse.java` | 14 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java` | 19 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripsResponse.java` | 14 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/UserPublicResponse.java` | 11 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java` | 16 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 18, 29, 36, 47, 59, 74, 92, 99, 107 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/AuthException.java` | 8 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ExternalPlaceException.java` | 8, 13 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 15 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripException.java` | 14 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripPeriodConflictException.java` | 10 |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 22, 28 |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/SecurityErrors.java` | 13 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Auth.java` | 21 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java` | 56, 57, 69, 83 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 89 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Trip.java` | 70, 81, 96 |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 65, 66, 78 |
| `src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java` | 21, 28, 39, 56 |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 50, 51, 52, 53, 63, 70, 85, 90, 95, 117, 146, 157, 180 |
| `src/main/java/ufcg/software/engineering/trip/share/service/FirebaseTokenService.java` | 16, 20 |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 33, 34, 42, 43, 53, 70, 76, 77, 93, 103, 117, 122, 127 |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 37, 38, 39, 46, 54, 67, 72, 92, 107, 116, 124, 133, 143, 149, 155 |
| `src/main/java/ufcg/software/engineering/trip/share/service/UserService.java` | 20, 25, 38 |

### LocalVariableCouldBeFinal (71) — prioridade 3

| Arquivo | Linhas |
| --- | --- |
| `src/main/java/ufcg/software/engineering/trip/share/config/FirebaseConfig.java` | 21 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceData.java` | 78 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 30, 49, 77 |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 75, 93, 100, 108, 115 |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 30, 36, 46 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Auth.java` | 25 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java` | 58 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 90 |
| `src/main/java/ufcg/software/engineering/trip/share/models/TimeConstraint.java` | 30 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Trip.java` | 71 |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 67 |
| `src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java` | 30, 44, 50, 51 |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 97, 98, 100, 103, 119, 120, 123, 127, 131, 132, 158 |
| `src/main/java/ufcg/software/engineering/trip/share/service/FirebaseTokenService.java` | 22, 25 |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 44, 46, 47, 58, 59, 60, 61, 78, 79, 80, 81, 87, 95, 104, 109 |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 47, 49, 55, 57, 60, 73, 74, 75, 80, 95, 96, 97, 99, 108, 119, 125, 134, 135 |
| `src/main/java/ufcg/software/engineering/trip/share/service/UserService.java` | 26, 39 |

### ShortVariable (31) — prioridade 3

| Arquivo | Linhas |
| --- | --- |
| `src/main/java/ufcg/software/engineering/trip/share/controller/ItineraryController.java` | 32, 39, 47, 53, 61 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/TripController.java` | 39, 52, 59, 68, 76 |
| `src/main/java/ufcg/software/engineering/trip/share/controller/UserController.java` | 23 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceData.java` | 45, 68 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryConflict.java` | 6 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java` | 8 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/PlaceResponse.java` | 7 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripDeletePreview.java` | 9 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java` | 9 |
| `src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java` | 9 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Activity.java` | 25 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Auth.java` | 16 |
| `src/main/java/ufcg/software/engineering/trip/share/models/CartItem.java` | 22 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Itinerary.java` | 24 |
| `src/main/java/ufcg/software/engineering/trip/share/models/ItineraryDay.java` | 25 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 26 |
| `src/main/java/ufcg/software/engineering/trip/share/models/PlaceOpeningHours.java` | 21 |
| `src/main/java/ufcg/software/engineering/trip/share/models/TermsAcceptance.java` | 22 |
| `src/main/java/ufcg/software/engineering/trip/share/models/Trip.java` | 26 |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 20 |
| `src/main/java/ufcg/software/engineering/trip/share/repository/ItineraryRepository.java` | 13 |
| `src/main/java/ufcg/software/engineering/trip/share/service/UserService.java` | 38 |

### LawOfDemeter (20) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java` | 19 | Call to `getTrip` on foreign value `itinerary` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java` | 22 | Call to `getId` on foreign value `itinerary.getPlace()` (degree 2) |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ItineraryResponse.java` | 22 | Call to `getPlace` on foreign value `itinerary` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/dto/TripResponse.java` | 22 | Call to `getUser` on foreign value `trip` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java` | 17 | Call to `getAuth` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/dto/UserResponse.java` | 17 | Call to `getAuth` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/AuthService.java` | 32 | Call to `getStatus` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 78 | Call to `getInputStream` on foreign value `resource` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 80 | Call to `getStartDate` on foreign value `itinerary` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 81 | Call to `getEndDate` on foreign value `itinerary` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 106 | Call to `getStatus` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 111 | Call to `getId` on foreign value `trip.getUser()` (degree 2) |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 111 | Call to `getUser` on foreign value `trip` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 74 | Call to `getStartDate` on foreign value `trip` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 75 | Call to `getEndDate` on foreign value `trip` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 127 | Call to `getStatus` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 137 | Call to `getId` on foreign value `trip.getUser()` (degree 2) |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 137 | Call to `getUser` on foreign value `trip` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/UserService.java` | 29 | Call to `getStatus` on foreign value `user` (degree 1) |
| `src/main/java/ufcg/software/engineering/trip/share/service/UserService.java` | 42 | Call to `getStatus` on foreign value `user` (degree 1) |

### OnlyOneReturn (12) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceData.java` | 76 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 47 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 68 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 75 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 77 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 85 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 102 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 118 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 34 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 41 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 76 | A method should have only one exit point, and that should be the last statement in the method |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 129 | A method should have only one exit point, and that should be the last statement in the method |

### LongVariable (10) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ExternalPlaceException.java` | 4 | Avoid excessively long variable names like SOURCE_UNAVAILABLE |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 6 | Avoid excessively long variable names like PERIOD_OUTSIDE_TRIP |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 7 | Avoid excessively long variable names like DAYS_OUTSIDE_PERIOD |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 8 | Avoid excessively long variable names like CONFIRMATION_REQUIRED |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 9 | Avoid excessively long variable names like ITINERARY_NOT_FOUND |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripException.java` | 6 | Avoid excessively long variable names like INVALID_PAGINATION |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripException.java` | 7 | Avoid excessively long variable names like CONFIRMATION_REQUIRED |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 75 | Avoid excessively long variable names like estimatedDurationMinutes |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 28 | Avoid excessively long variable names like itineraryRepository |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 33 | Avoid excessively long variable names like itineraryRepository |

### ImmutableField (7) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/models/Activity.java` | 59 | Field 'timeConstraint' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/CartItem.java` | 49 | Field 'timeConstraint' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/ItineraryDay.java` | 38 | Field 'departureTime' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/ItineraryDay.java` | 42 | Field 'returnTime' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/Trip.java` | 44 | Field 'interests' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 47 | Field 'role' may be declared final |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 51 | Field 'status' may be declared final |

### MissingSerialVersionUID (5) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/AuthException.java` | 3 | Classes implementing Serializable should set a serialVersionUID |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ExternalPlaceException.java` | 3 | Classes implementing Serializable should set a serialVersionUID |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 3 | Classes implementing Serializable should set a serialVersionUID |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripException.java` | 3 | Classes implementing Serializable should set a serialVersionUID |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripPeriodConflictException.java` | 7 | Classes implementing Serializable should set a serialVersionUID |

### UseExplicitTypes (5) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/config/FirebaseConfig.java` | 20 | Use Explicit Types |
| `src/main/java/ufcg/software/engineering/trip/share/config/FirebaseConfig.java` | 21 | Use Explicit Types |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 93 | Use Explicit Types |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 46 | Use Explicit Types |
| `src/main/java/ufcg/software/engineering/trip/share/service/FirebaseTokenService.java` | 25 | Use Explicit Types |

### AvoidFieldNameMatchingMethodName (4) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/AuthException.java` | 6 | Field reason has the same name as a method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ExternalPlaceException.java` | 6 | Field reason has the same name as a method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ItineraryException.java` | 13 | Field reason has the same name as a method |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/TripException.java` | 12 | Field reason has the same name as a method |

### AtLeastOneConstructor (3) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/config/FirebaseConfig.java` | 17 | Each class should declare at least one constructor |
| `src/main/java/ufcg/software/engineering/trip/share/config/SecurityConfig.java` | 16 | Each class should declare at least one constructor |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 16 | Each class should declare at least one constructor |

### ShortClassName (3) — prioridade 4

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/models/Auth.java` | 13 | Avoid short class names like Auth |
| `src/main/java/ufcg/software/engineering/trip/share/models/Trip.java` | 23 | Avoid short class names like Trip |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 17 | Avoid short class names like User |

### UseObjectForClearerAPI (3) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceSearchQuery.java` | 37 | Rather than using a lot of String arguments, consider using a container object for those values. |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 65 | Rather than using a lot of String arguments, consider using a container object for those values. |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 78 | Rather than using a lot of String arguments, consider using a container object for those values. |

### AvoidDuplicateLiterals (2) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 28 | The String literal "text" appears 10 times in this file; the first occurrence is on line 28 |
| `src/main/java/ufcg/software/engineering/trip/share/models/User.java` | 39 | The String literal "text" appears 4 times in this file; the first occurrence is on line 39 |

### AvoidLiteralsInIfCondition (2) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/SecurityErrors.java` | 17 | Avoid using literals such as 401 in if statements |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 124 | Avoid using literals such as 200 in if statements |

### DoNotUseThreads (2) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 110 | To be compliant to J2EE, a webapp should not use any thread. |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 139 | To be compliant to J2EE, a webapp should not use any thread. |

### TooManyStaticImports (2) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/ItineraryService.java` | 1 | Too many static imports may lead to messy code |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 1 | Too many static imports may lead to messy code |

### CallSuperInConstructor (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/handlers/FirebaseAuthenticationFilter.java` | 22 | It is a good practice to call super() in a constructor |

### ControlStatementBraces (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 94 | This statement should have braces |

### CouplingBetweenObjects (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 1 | A value of 21 may denote a high amount of coupling within the class (threshold: 20) |

### CyclomaticComplexity (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java` | 117 | The method 'fetchPlaces(ExternalPlaceSearchQuery)' has a cyclomatic complexity of 13. |

### PreserveStackTrace (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/FirebaseTokenService.java` | 28 | Thrown exception does not preserve the stack trace of exception 'exception' on all code paths |

### SignatureDeclareThrowsException (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/config/SecurityConfig.java` | 19 | A method/constructor should not explicitly throw java.lang.Exception |

### TooManyFields (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/models/Place.java` | 23 | Too many fields |

### TooManyMethods (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/service/TripService.java` | 30 | This class has too many methods, consider refactoring it. |

### UnnecessaryFullyQualifiedName (1) — prioridade 4

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/exceptions/ApiExceptionHandler.java` | 83 | Unnecessary qualifier 'java.util': 'Set' is already in scope because it is imported in this file |

### UseUtilityClass (1) — prioridade 3

| Arquivo | Linha | Mensagem |
| --- | ---: | --- |
| `src/main/java/ufcg/software/engineering/trip/share/Application.java` | 7 | All methods are static. Consider adding a private no-args constructor to prevent instantiation. |

