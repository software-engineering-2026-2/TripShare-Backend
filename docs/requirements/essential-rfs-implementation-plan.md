# Plano de implementação — RF-01, RF-02, RF-04 e RF-06

**Estado:** proposta, aguardando as decisões da seção 2. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `5fff7fa`.

Este plano trata dos quatro RFs essenciais que hoje estão parciais no backend. RF-01, RF-04 e RF-06 exigem código; o RF-02 exige só uma decisão e o ajuste da documentação (seção 3). Os textos oficiais estão na [especificação](../especificacao-do-projeto.md#8-requisitos-funcionais).

## 1. Resumo

| Entrega | RF | O que muda para quem usa a API | Depende de |
| --- | --- | --- | --- |
| PR 1 | RF-01 | `POST /auth/register` passa a exigir o aceite dos termos. | D2 |
| PR 2 | RF-04 | Novas rotas para buscar e escolher o destino; a viagem passa a ter destino. | D3, D4 |
| PR 3 | RF-06 | Novas rotas de detalhe de um local. | D5, D6 |

- Os três PRs são independentes e podem ser feitos em paralelo.
- **Nenhuma migration é necessária.** A V2 já criou `terms_acceptances`, `trips.destination_place_id`, as colunas de detalhe de `places` e `place_opening_hours`.
- O PR 2 também destrava o Feed Explorar (RF-07). Hoje nenhuma rota permite cadastrar uma cidade, então o feed só encontra destino em dados de seed.

## 2. Decisões necessárias

As recomendações são propostas, não regras aprovadas. O restante do plano supõe que elas foram aceitas.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D1 | O RF-02 pode ser considerado implementado no backend sem rota de logout? | Sim. O logout é o `signOut` do Firebase, feito pelo frontend, como já documentado em [autenticação](../auth.md). | Uma rota de logout com `Bearer` teria de revogar a sessão no Firebase e verificar a revogação a cada requisição. |
| D2 | Quem define a versão vigente dos termos? (Q-03) | O backend, por configuração. O frontend envia a versão do texto que exibiu, e o backend recusa versões diferentes. | Aceitar qualquer versão enviada, sem garantia de que é a vigente. |
| D3 | Qual serviço identifica cidades? | Open-Meteo Geocoding (dados GeoNames): sem chave, nomes em português, retorna região, país e coordenadas. | Outro provedor muda somente o cliente HTTP do PR 2. |
| D4 | Definir o destino cria uma parada automaticamente? (Q-01) | Não. O destino fica em `trips.destination_place_id`, e o feed já o consulta antes das paradas. | Criar a parada exige regras para quando o período ou o destino mudar. |
| D5 | Contratar os campos Premium do Foursquare? (Q-08) | Não agora. Manter a decisão já adotada no Feed Explorar. | Ver a limitação abaixo. |
| D6 | Estimar a duração da visita por tipo de local? | Não agora: devolver `null` quando o catálogo não tiver o valor. | A equipe precisa aprovar uma duração padrão por `PlaceType`, marcada como estimada. |

**Limitação causada por D5.** Descrição, horários, fotos e preço são [campos Premium](https://docs.foursquare.com/fsq-developers-places/reference/response-fields). Sem eles, a rota de detalhe terá esses campos no contrato, mas `description`, `photoUrl` e `priceLevel` virão `null` para os locais do Foursquare, e os horários serão os estimados por tipo. O RF-06 permite isso ("quando disponíveis"), mas a tela mostrará "Não informado" com frequência.

**Licença do D3.** A API gratuita da Open-Meteo é restrita a [uso não comercial](https://open-meteo.com/en/terms), com menos de 10.000 chamadas por dia e atribuição CC BY 4.0. Serve ao projeto acadêmico, mas precisa ser revista se o produto virar comercial.

## 3. PR 1 — RF-01: aceite dos termos

### Contrato

`POST /auth/register` ganha dois campos:

```json
{
  "uuid": "firebase-uid-alex",
  "username": "alex",
  "name": "Alex Lima",
  "termsOfUseVersion": "1.0",
  "privacyPolicyVersion": "1.0"
}
```

| Situação | Resposta |
| --- | --- |
| Versões iguais às vigentes | `201`; grava o perfil e os dois aceites |
| Versão ausente ou diferente da vigente | `400` com `Current terms must be accepted`; nada é gravado |

### Tarefas

1. Configurar `app.legal.terms-of-use-version` e `app.legal.privacy-policy-version`, com variáveis de ambiente, em `application.properties`, `.env.example` e `docker-compose.yaml`. O banco limita a versão a 20 caracteres.
2. Adicionar os campos a `RegisterRequest` **sem** `@NotBlank`. Com a anotação, a resposta seria o genérico `Invalid request body`, e o frontend não saberia que precisa pedir o aceite.
3. Adicionar `TERMS_NOT_ACCEPTED` a `AuthException` e mapeá-lo em `ApiExceptionHandler`.
4. Criar `TermsAcceptance.create(...)` e `TermsAcceptanceRepository`.
5. Em `AuthService.register`, validar as versões e gravar os dois aceites na transação do perfil. A data vem do servidor.
6. Limitar `bio` a 500 e `hometown` a 120 caracteres no cadastro, como já ocorre em `PATCH /users/me`. Hoje o cadastro não tem limite, embora o RF-01 preveja essa recusa.
7. Atualizar os oito arquivos de teste que chamam `/auth/register` ou constroem `RegisterRequest`.

### Critérios de aceite

- [ ] Cadastro válido grava exatamente dois registros em `terms_acceptances`, com documento, versão e data.
- [ ] Versão ausente, vazia ou antiga retorna `400`, sem criar `auth` nem `users`.
- [ ] Cadastro duplicado continua retornando `409`, sem novos aceites.
- [ ] Se a gravação do aceite falhar, o perfil é revertido (teste com PostgreSQL).

### Atenção

- **Quebra de contrato:** o cadastro do frontend atual deixará de funcionar. Publicar as duas partes juntas.
- **Contas existentes:** não têm aceite registrado. Pedir um novo aceite a elas, ou quando a versão mudar, está fora do texto do RF-01 e precisa de decisão própria.

## 4. PR 2 — RF-04: destino da viagem

> **Seção desatualizada.** Os destinos passaram a ter tabela própria. Vale o [plano do RF-04](RF-04/requisitos.md).

### Fluxo

1. O usuário digita "Gramado", e o frontend chama `GET /destinations?query=Gramado`.
2. A API devolve as opções, e o usuário escolhe uma.
3. O frontend chama `POST /destinations` com a opção. A API a grava em `places` e devolve o `placeId`.
4. O frontend envia `destinationPlaceId` em `POST /trips`.

O passo 3 separado evita chamar um serviço externo dentro da transação da viagem. Também atende às **paradas** sem alterar suas rotas: elas já aceitam `placeId`, mas hoje não há como obter o de uma cidade.

### Contrato

**`GET /destinations?query=`** — de 2 a 100 caracteres. Retorna até 10 opções; sem resultado, `200` com `[]`.

```json
[
  {
    "source": "GEONAMES",
    "externalId": "3403642",
    "name": "Campina Grande",
    "municipality": "Campina Grande",
    "region": "Paraíba",
    "country": "Brasil",
    "countryCode": "BR",
    "latitude": -7.23056,
    "longitude": -35.88111
  }
]
```

`municipality` é necessário porque região e país nem sempre bastam: a busca por "Gramado" devolve três resultados no Rio Grande do Sul.

**`POST /destinations`** — recebe `source` e `externalId`. O backend consulta o provedor pelo ID e não confia em nome ou coordenadas do cliente. Retorna `200` com `placeId`, `name`, `region` e `countryCode`. Repetir a chamada devolve o mesmo `placeId`.

**`POST /trips` e `PATCH /trips/{id}`** — aceitam `destinationPlaceId`. Ele é opcional, conforme a decisão registrada em Q-01. No PATCH, `null` preserva o destino atual, como nas demais convenções da API.

**Respostas de viagem** — ganham `destination` (`placeId`, `name`, `region`, `countryCode`) ou `null`.

| Situação | Resposta |
| --- | --- |
| `query` curta ou longa demais, ou `source` não suportado | `400` |
| Destino inexistente no provedor ou `destinationPlaceId` inexistente | `404` com `Destination not found`; a viagem não é salva |
| Provedor indisponível | `503` com `External place source unavailable` |

### Tarefas

1. Criar `DestinationClient`, seguindo o padrão de `ExternalPlaceClient` (`HttpClient`, timeout configurável e `ExternalPlaceException`). Buscar com `language=pt`.
2. Filtrar os resultados por tipo: cidades e povoados (`PPL*`) e ilhas (`ISL`). A busca também devolve aeroportos e montanhas.
3. Criar `DestinationService` e `DestinationController`, exigindo perfil ativo. Importar com o `PlaceRepository.insertExternalPlace` existente, que já trata importações simultâneas.
4. Adicionar o destino a `Trip.create`, `Trip.update`, `CreateTripRequest`, `UpdateTripRequest`, `TripResponse` e `TripService`.
5. Carregar o destino junto com a lista em `TripRepository.findByUserId` (`@EntityGraph`), para não fazer uma consulta por viagem.
6. Adicionar um teste do feed com uma viagem criada pela API, com destino e sem paradas.

### Critérios de aceite

- [ ] Nome ambíguo devolve várias opções distinguíveis por município, região e país.
- [ ] Viagem criada com destino o devolve na criação, na consulta, na lista e na edição.
- [ ] Destino inexistente não cria viagem.
- [ ] Viagem sem destino continua funcionando.
- [ ] Trocar o destino preserva paradas, carrinho e roteiro.
- [ ] Importações simultâneas do mesmo destino geram um único registro em `places` (teste com PostgreSQL; a instrução usa `ON CONFLICT`).
- [ ] Um usuário novo chega ao Feed Explorar usando somente a API, sem seed.

### Atenção

A consulta por ID (`/v1/get?id=`) respondeu corretamente em teste manual, mas não foi localizada na documentação pública da Open-Meteo. Confirmar antes de implementar. Alternativa: receber também o texto da busca em `POST /destinations`, refazê-la e localizar o ID no resultado.

## 5. PR 3 — RF-06: detalhes de locais

### Contrato

Duas rotas com a mesma resposta, porque os cards do feed ainda não têm `placeId`:

| Rota | Uso |
| --- | --- |
| `GET /places/{placeId}` | Local já no catálogo: atividade, parada ou carrinho. Não chama serviço externo. |
| `GET /places/external/{source}/{externalId}` | Card do Feed Explorar. Usa o catálogo, se o local já existir; caso contrário, consulta o Foursquare, sem gravar. |

```json
{
  "placeId": null,
  "source": "FOURSQUARE",
  "externalId": "example-place-id",
  "name": "Museu do bairro",
  "category": "Museum",
  "placeType": "MUSEUM",
  "description": null,
  "address": "Rua Exemplo, 10",
  "neighborhood": null,
  "region": "PB",
  "countryCode": "BR",
  "latitude": -7.23,
  "longitude": -35.88,
  "openingHours": [{"weekday": 2, "opensAt": "09:00", "closesAt": "17:00"}],
  "openingHoursEstimated": true,
  "estimatedDurationMinutes": null,
  "priceLevel": null,
  "photoUrl": null
}
```

Campos desconhecidos vêm `null`, e o frontend exibe "Não informado". `source` identifica a origem dos dados. O `source_url` gravado hoje não é exposto, porque o `link` do Foursquare é o endereço da API, não uma página para o usuário.

**Horários**, nesta ordem:

1. Registros de `place_opening_hours`: `openingHoursEstimated: false`.
2. Horário padrão do `PlaceType`: `openingHoursEstimated: true`.
3. Sem tipo reconhecido: lista vazia e `false`.

| Situação | Resposta |
| --- | --- |
| `source` não suportado ou `externalId` inválido | `400` |
| Local inexistente no catálogo ou no provedor | `404` com `Place not found` |
| Foursquare indisponível | `503` com `External place source unavailable` |

### Tarefas

1. Criar `PlaceDetailResponse`, `PlaceDetailService` e `PlaceController`, exigindo perfil ativo.
2. Criar um repositório para `PlaceOpeningHours`, ordenado por dia e horário de abertura.
3. Reutilizar no detalhe externo a conversão que hoje está em `TripCartService.importPlace` (coordenadas, país, endereço, bairro, categoria e preço), extraindo-a para uso comum.
4. Acrescentar a `GET /trips/{id}/places` os campos `source`, `externalId`, `category`, `neighborhood`, `photoUrl`, `priceLevel` e `estimatedDurationMinutes`. Os horários ficam só no detalhe, para não gerar uma consulta por local.
5. Validar o formato de `externalId` antes da consulta. O cache do `ExternalPlaceClient` não tem limite nem expiração, e a rota nova deixa o cliente escolher a chave. Definir um tamanho máximo para ele neste PR.

### Critérios de aceite

- [ ] Um card do feed abre seus detalhes sem criar registro em `places`.
- [ ] O mesmo local, depois de adicionado ao carrinho, devolve `placeId` pelas duas rotas.
- [ ] Horário do catálogo tem prioridade e não vem marcado como estimado.
- [ ] Local sem dados opcionais retorna `200` com `null`, sem valores inventados.
- [ ] Local inexistente retorna `404`, e falha do provedor retorna `503`.
- [ ] `GET /trips/{id}/places` mantém os campos atuais e acrescenta os novos.

## 7. Conclusão de cada PR

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, a página de cada rota em `docs/api/` e o índice `docs/api/README.md` atualizados. O índice passa de 22 para 26 operações ao final: duas de destinos e duas de locais.
3. Na [especificação](../especificacao-do-projeto.md): situação do RF, quadro-resumo, matriz de rastreabilidade e questões resolvidas (Q-01 no PR 2, Q-03 no PR 1 e Q-08 no PR 3).

## 8. Fora deste plano

- Sessão por cookie e rota de logout no backend (seção 3).
- Gestão do carrinho, restrições, roteiro inteligente, mapa e preferências (RF-09, RF-10, RF-11, RF-15 e RF-16).
- Telas, mapa e textos dos termos, que são do frontend e da equipe.
- Novo aceite para contas existentes ou em mudança de versão.
- Remover o destino de uma viagem: o contrato só permite trocá-lo, como ocorre com o local das paradas.
