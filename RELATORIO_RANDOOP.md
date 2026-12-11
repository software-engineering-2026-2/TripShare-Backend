# Relatório: geração automática de testes com Randoop

**Projeto:** TripShare Backend  
**Módulo:** `trip.share`  
**Data da execução:** 10/12/2026  
**Branch:** `all-tests`  
**Commit base:** `c3201c6`  
**Ferramenta:** Randoop 4.3.4

## 1. Objetivo

Automatizar a geração e a execução de testes unitários com o Randoop para as classes de valor do backend e comparar a cobertura obtida com a dos testes existentes, usando o mesmo código de produção e a mesma instrumentação JaCoCo.

O trabalho não altera a lógica de negócio, não remove testes existentes e não adiciona os testes gerados ao `src/test/java`. Os artefatos do Randoop ficam isolados em `target/randoop/`.

## 2. Ambiente e ferramentas

| Item | Versão/configuração |
|---|---|
| Runtime Java | OpenJDK 21.0.13.1 |
| Compilação do projeto | Java 17 (`java.version=17`) |
| Compilação dos testes gerados | `javac --release 17` |
| Maven Wrapper | 3.10.0 |
| Spring Boot | 4.1.1 |
| JUnit dos testes existentes | JUnit Jupiter 6.0.3 |
| JUnit dos testes gerados | JUnit 4.13.2 + Hamcrest 1.3 |
| Randoop | 4.3.4 |
| JaCoCo | 0.8.16 |
| Banco dos testes existentes | H2 (perfil de teste) |

O Randoop 4.3.4 gera testes no formato JUnit 4. Como o projeto usa JUnit Jupiter 6, os testes gerados **não** foram colocados no ciclo do Surefire. Eles são compilados e executados separadamente com `org.junit.runner.JUnitCore`, usando JUnit 4.13.2 apenas no classpath de execução.

## 3. Classes analisadas

Foram selecionadas 42 classes binárias: DTOs/records, enums, exceções simples e value objects. A lista está em `trip.share/scripts/randoop-classes.txt`.

```text
dto:        27 classes (requests, responses, records internos de ExternalPlaceData,
            ExternalPlaceSearchQuery, TripDeletePreview e ItineraryImpact)
exceptions:  9 classes (AuthException, ExternalPlaceException, ItineraryException,
            TripException, TripPeriodConflictException e seus enums Reason)
models:      5 classes (LegalDocument, TimeConstraint, TimeConstraintType,
            UserRole, UserStatus)
service:     1 classe  (AuthenticatedUser)
```

### 3.1 Classes excluídas e justificativa

| Grupo | Motivo da exclusão |
|---|---|
| `service.TripService`, `ItineraryService`, `AuthService`, `UserService` | Dependem de repositórios, `FirebaseAuth` ou contexto Spring; o Randoop não injeta mocks. |
| `service.ExternalPlaceClient` | Métodos públicos fazem chamadas HTTP reais ao Foursquare. |
| `service.FirebaseTokenService` | Exige uma instância de `FirebaseAuth` e credenciais. |
| Entidades JPA (`Trip`, `Place`, `User`, `Itinerary`, `Activity`, `CartItem`, `Interest`, `ItineraryDay`, `Auth`, `TermsAcceptance`, `PlaceOpeningHours`) | Construtor protegido/estado gerenciado pelo Hibernate; a construção direta não representa o uso real. |
| Controllers, configurações e handlers | Dependem do contexto web/Spring Security. |
| Métodos estáticos `from(...)` dos DTOs | Dependem de entidades JPA; foram omitidos com `--omit-methods='.*\.from'` para evitar testes baseados apenas em `null`. |

## 4. Configuração do Randoop

| Opção | Valor |
|---|---|
| `--classlist` | `scripts/randoop-classes.txt` (42 classes) |
| `--time-limit` | `300` segundos (limite superior) |
| `--output-limit` | `500` sequências de teste |
| `--maxsize` | `50` |
| `--only-test-public-members` | `true` |
| `--junit-package-name` | `randoop.generated` |
| `--junit-output-dir` | `target/randoop/generated` |
| `--randomseed` | `20261210` |
| `--omit-methods` | `.*\.from` |
| `--check-compilable` | `true` |
| Memória da JVM | `-Xmx2g` |

A geração terminou ao atingir o limite de saída, não o limite de tempo. O log registrou 764 passos e 503 sequências geradas em aproximadamente 13 segundos. Portanto, aumentar apenas `--time-limit` não ampliaria a geração; seria necessário elevar também `--output-limit`.

## 5. Automação criada

| Arquivo | Função |
|---|---|
| `trip.share/scripts/randoop.sh` | Orquestra os comandos `existing`, `generate`, `randoop`, `union`, `compare` e `all`. |
| `trip.share/scripts/randoop-classes.txt` | Lista curada das 42 classes-alvo. |
| `trip.share/scripts/randoop_compare.py` | Lê os XMLs do JaCoCo e gera a tabela comparativa. |
| `trip.share/pom.xml` | Adiciona o `jacoco-maven-plugin` 0.8.16 (`prepare-agent` e `report`). |

Comandos disponíveis:

```bash
cd trip.share

./scripts/randoop.sh existing   # testes existentes + cobertura JaCoCo
./scripts/randoop.sh generate   # baixa/configura o Randoop e gera os testes
./scripts/randoop.sh randoop    # compila e executa os testes gerados + cobertura
./scripts/randoop.sh union      # une as execuções JaCoCo
./scripts/randoop.sh compare    # gera target/randoop/comparison.md
./scripts/randoop.sh all        # fluxo completo
```

O download do Randoop é feito uma única vez em `~/.cache/trip-share/randoop/4.3.4` (configurável por `RANDOOP_CACHE_DIR`). JUnit 4, Hamcrest, o CLI e o agente do JaCoCo são copiados para `target/randoop/lib` via Maven, sem alterar as dependências do projeto.

## 6. Resultados da geração

| Item | Resultado |
|---|---|
| Classes-alvo | 42 |
| Membros públicos considerados | 296 |
| Passos executados | 764 |
| Sequências geradas | 503 |
| Testes de regressão gerados | 254 métodos (`RegressionTest0`) |
| Testes reveladores de erro gerados | 9 métodos (`ErrorTest0`) |
| Total de métodos de teste gerados | 263 |
| Compilação com `javac --release 17` | Sucesso |
| Limite que encerrou a geração | `--output-limit=500` |

Os arquivos gerados ficam em `target/randoop/generated/randoop/generated/` e não são versionados.

## 7. Resultados de execução

### 7.1 Testes existentes

```text
Tests run: 164, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

A suíte existente continua passando integralmente após a inclusão do JaCoCo.

### 7.2 Testes gerados pelo Randoop

| Suíte | Testes | Resultado |
|---|---:|---|
| `randoop.generated.RegressionTest` | 254 | 254 aprovados, 0 falhas |
| `randoop.generated.ErrorTest` | 9 | 9 falhas esperadas, todas do mesmo tipo |

Tempo de execução: aproximadamente 0,17 s para `RegressionTest` e 0,05 s para `ErrorTest`.

As 9 falhas do `ErrorTest` são todas `java.lang.AssertionError: Post-condition: result must be non-null`. Elas ocorrem quando o Randoop constrói `CreateItineraryRequest` ou `CreateTripRequest` com datas `null` e chama `startDate()`/`endDate()`, verificando o contrato de que o retorno não deveria ser nulo. Seis falhas atingem `CreateItineraryRequest` e três atingem `CreateTripRequest`.

**Análise:** não foi confirmado defeito de produção. As anotações `@NotNull` desses records são validadas pelo Bean Validation no fluxo HTTP da API, não pelo construtor canônico do record. A construção direta com `null` é possível em Java, e o acessor apenas devolve o valor recebido. Para o contexto da aplicação, as 9 falhas são falsos positivos do contrato genérico do Randoop. Caso o time queira endurecer os DTOs, uma alternativa seria validar `Objects.requireNonNull` nos construtores compactos, mas isso seria uma mudança de comportamento e não foi feita nesta tarefa.

Nenhum outro tipo de falha foi observado nos testes gerados.

## 8. Comparação de cobertura

A cobertura foi medida com o mesmo `target/classes` e o mesmo agente JaCoCo. Foram gerados três relatórios:

- `target/site/jacoco/` — somente testes existentes;
- `target/site/jacoco-randoop/` — somente testes do Randoop;
- `target/site/jacoco-union/` — união das duas execuções.

### 8.1 Projeto inteiro (66 classes com código executável)

| Conjunto | Linhas | Ramos | Métodos | Classes |
|---|---:|---:|---:|---:|
| Testes existentes | 549/624 (88,0%) | 181/266 (68,0%) | 158/175 (90,3%) | 63/66 (95,5%) |
| Randoop | 109/624 (17,5%) | 28/266 (10,5%) | 52/175 (29,7%) | 39/66 (59,1%) |
| União | 552/624 (88,5%) | 186/266 (69,9%) | 160/175 (91,4%) | 65/66 (98,5%) |

**Ganho da união sobre os testes existentes:**

| Métrica | Ganho absoluto | Ganho percentual |
|---|---:|---:|
| Linhas | +3 | +0,5 pp |
| Ramos | +5 | +1,9 pp |
| Métodos | +2 | +1,1 pp |
| Classes | +2 | +3,0 pp |

### 8.2 Escopo das 42 classes-alvo do Randoop

Esta visão é a comparação mais justa, pois restringe o denominador às classes que o Randoop recebeu para testar.

| Conjunto | Linhas | Ramos | Métodos | Classes |
|---|---:|---:|---:|---:|
| Testes existentes | 147/157 (93,6%) | 31/63 (49,2%) | 60/62 (96,8%) | 40/42 (95,2%) |
| Randoop | 109/157 (69,4%) | 28/63 (44,4%) | 52/62 (83,9%) | 39/42 (92,9%) |
| União | 150/157 (95,5%) | 36/63 (57,1%) | 62/62 (100,0%) | 42/42 (100,0%) |

**Ganho da união sobre os testes existentes nesse escopo:**

| Métrica | Ganho absoluto | Ganho percentual |
|---|---:|---:|
| Linhas | +3 | +1,9 pp |
| Ramos | +5 | +7,9 pp |
| Métodos | +2 | +3,2 pp |
| Classes | +2 | +4,8 pp |

### 8.3 Classes e métodos recém-cobertos

| Classe | Existentes | Randoop | União | Delta |
|---|---:|---:|---:|---:|
| `dto.TripDeletePreview` | 0/1 (0,0%) | 1/1 (100,0%) | 1/1 (100,0%) | +100,0 pp |
| `dto.TripDeletePreview$ItineraryImpact` | 0/1 (0,0%) | 1/1 (100,0%) | 1/1 (100,0%) | +100,0 pp |
| `dto.ExternalPlaceSearchQuery` | 26/31 (83,9%) | 27/31 (87,1%) | 27/31 (87,1%) | +3,2 pp |

Os dois únicos métodos cobertos exclusivamente pelo Randoop são os construtores de `TripDeletePreview` e `TripDeletePreview$ItineraryImpact`. Nenhum outro método passou de 0% para cobertura positiva; os demais métodos dessas classes e do restante do escopo já eram cobertos pela suíte existente.

### 8.4 Ramos adicionais cobertos pela união

| Classe | Método | Existentes | União |
|---|---|---:|---:|
| `dto.ExternalPlaceData$Photo` | `url` | 6/12 | 7/12 |
| `dto.ExternalPlaceSearchQuery` | `<init>` | 10/14 | 12/14 |
| `dto.ExternalPlaceSearchQuery` | `normalize` | 3/4 | 4/4 |
| `exceptions.TripPeriodConflictException` | `<init>` | 1/2 | 2/2 |

A tabela completa, com as 66 classes, está em `target/randoop/comparison.md` e nos relatórios HTML do JaCoCo.

## 9. Interpretação dos resultados

1. **A suíte existente é forte e ampla.** Com 164 testes, ela cobre 88,0% das linhas do projeto e 93,6% das linhas das 42 classes-alvo. Isso inclui testes de API com MockMvc, serviços e integração com H2, que o Randoop não consegue reproduzir sem mocks.
2. **O Randoop sozinho cobre menos.** No projeto inteiro, 17,5% das linhas; no escopo das classes-alvo, 69,4%. Isso é esperado: o Randoop não conhece o fluxo de negócio, não injeta dependências e não monta cenários de API.
3. **O valor do Randoop foi complementar, não substitutivo.** Ele cobriu duas classes que a suíte existente não tocava (`TripDeletePreview` e `ItineraryImpact`) e adicionou cinco ramos, principalmente nas validações de `ExternalPlaceSearchQuery` e no construtor de `TripPeriodConflictException`.
4. **Três classes-alvo não foram cobertas pelo Randoop:** `ExternalPlaceData`, `UserPublicResponse` e `AuthenticatedUser`. A geração parou pelo limite de saída antes de explorar todas as combinações. Aumentar `--output-limit` (e, se necessário, `--time-limit`) pode cobri-las em uma próxima execução.
5. **Os testes gerados não substituem os existentes.** Eles não verificam regras de negócio, autenticação, persistência ou respostas HTTP. Servem como complemento para contratos básicos de value objects (`equals`, `hashCode`, `toString`, acessores e validações simples).

## 10. Possíveis defeitos

Não foi identificado defeito de produção pela execução do Randoop.

As 9 falhas do `ErrorTest` são falsos positivos do contrato de não-nulidade aplicado a acessores de records construídos diretamente com `null`. O fluxo real da API valida os campos com Bean Validation antes de usar os DTOs. O relatório registra a limitação em vez de tratá-la como bug confirmado.

## 11. Limitações

- O Randoop 4.3.4 gera testes JUnit 4; a execução foi isolada com `JUnitCore`, sem alterar o Surefire nem os 164 testes existentes.
- Serviços Spring, controllers, entidades JPA e classes com HTTP ficaram fora do escopo por dependerem de infraestrutura, banco ou mocks.
- O perfil `database-it` (Testcontainers) não foi executado porque o ambiente não possui Docker; a comparação usa a suíte padrão com H2.
- A geração é limitada por `--output-limit=500`; o Randoop não explorou todo o espaço de estados das 42 classes.
- A cobertura do Randoop depende da seed e do limite de geração. A seed `20261210` foi fixada para permitir reprodução.
- Os testes gerados e os relatórios ficam em `target/`, portanto não são versionados.

## 12. Conclusão

O fluxo automatizado está funcional: os testes existentes continuam passando (164/164), o Randoop gera testes compiláveis (263 métodos), a suíte de regressão gerada passa (254/254) e a cobertura é comparada com o mesmo código e a mesma instrumentação.

O resultado quantitativo mostra que o Randoop **não substitui** a suíte existente, mas **complementa** a cobertura em classes de valor negligenciadas. O ganho no escopo das classes-alvo foi de +3 linhas, +5 ramos, +2 métodos e +2 classes, com destaque para `TripDeletePreview` e `ItineraryImpact`, que passaram de 0% para 100% de cobertura de linhas.

Como próximo passo, se o time quiser manter esse ganho no CI, a recomendação é criar testes manuais focados para `TripDeletePreview`/`ItineraryImpact` e para as validações de `ExternalPlaceSearchQuery`, em vez de versionar os testes gerados pelo Randoop. Os testes gerados podem ser reexecutados sob demanda com `./scripts/randoop.sh all`.

## 13. Artefatos gerados

| Caminho | Conteúdo |
|---|---|
| `target/randoop/generated/` | Código-fonte dos testes gerados |
| `target/randoop/randoop-generation.log` | Log da geração |
| `target/randoop/randoop-regression.log` | Resultado do `RegressionTest` |
| `target/randoop/randoop-error.log` | Resultado do `ErrorTest` |
| `target/site/jacoco/` | Cobertura dos testes existentes |
| `target/site/jacoco-randoop/` | Cobertura dos testes do Randoop |
| `target/site/jacoco-union/` | Cobertura da união |
| `target/randoop/comparison.md` | Tabela comparativa completa |
