# Plano de implementação — RF-04: destino da viagem

**Estado:** proposta, aguardando as decisões abaixo. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `5fff7fa`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens) · [Visão geral dos planos](../essential-rfs-implementation-plan.md)

## Objetivo

Permitir que o usuário busque, diferencie e escolha o destino da viagem. Também destrava o Feed Explorar (RF-07): hoje nenhuma rota permite cadastrar uma cidade, então o feed só encontra destino em dados de seed.

Nenhuma migration é necessária. A V2 já criou `trips.destination_place_id`. Este plano não depende dos outros RFs e pode ser implementado em paralelo.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita. Os códigos são os mesmos da visão geral.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D3 | Qual serviço identifica cidades? | Open-Meteo Geocoding (dados GeoNames): sem chave, nomes em português, retorna região, país e coordenadas. | Outro provedor muda somente o cliente HTTP. |
| D4 | Definir o destino cria uma parada automaticamente? (Q-01) | Não. O destino fica em `trips.destination_place_id`, e o feed já o consulta antes das paradas. | Criar a parada exige regras para quando o período ou o destino mudar. |

**Licença do D3.** A API gratuita da Open-Meteo é restrita a [uso não comercial](https://open-meteo.com/en/terms), com menos de 10.000 chamadas por dia e atribuição CC BY 4.0. Serve ao projeto acadêmico, mas precisa ser revista se o produto virar comercial.

## Fluxo

1. O usuário digita "Gramado", e o frontend chama `GET /destinations?query=Gramado`.
2. A API devolve as opções, e o usuário escolhe uma.
3. O frontend chama `POST /destinations` com a opção. A API a grava em `places` e devolve o `placeId`.
4. O frontend envia `destinationPlaceId` em `POST /trips`.

O passo 3 separado evita chamar um serviço externo dentro da transação da viagem. Também atende às **paradas** sem alterar suas rotas: elas já aceitam `placeId`, mas hoje não há como obter o de uma cidade.

## Contrato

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

## Tarefas

1. Criar `DestinationClient`, seguindo o padrão de `ExternalPlaceClient` (`HttpClient`, timeout configurável e `ExternalPlaceException`). Buscar com `language=pt`.
2. Filtrar os resultados por tipo: cidades e povoados (`PPL*`) e ilhas (`ISL`). A busca também devolve aeroportos e montanhas.
3. Criar `DestinationService` e `DestinationController`, exigindo perfil ativo. Importar com o `PlaceRepository.insertExternalPlace` existente, que já trata importações simultâneas.
4. Adicionar o destino a `Trip.create`, `Trip.update`, `CreateTripRequest`, `UpdateTripRequest`, `TripResponse` e `TripService`.
5. Carregar o destino junto com a lista em `TripRepository.findByUserId` (`@EntityGraph`), para não fazer uma consulta por viagem.
6. Adicionar um teste do feed com uma viagem criada pela API, com destino e sem paradas.

## Critérios de aceite

- [ ] Nome ambíguo devolve várias opções distinguíveis por município, região e país.
- [ ] Viagem criada com destino o devolve na criação, na consulta, na lista e na edição.
- [ ] Destino inexistente não cria viagem.
- [ ] Viagem sem destino continua funcionando.
- [ ] Trocar o destino preserva paradas, carrinho e roteiro.
- [ ] Importações simultâneas do mesmo destino geram um único registro em `places` (teste com PostgreSQL; a instrução usa `ON CONFLICT`).
- [ ] Um usuário novo chega ao Feed Explorar usando somente a API, sem seed.

## Atenção

A consulta por ID (`/v1/get?id=`) respondeu corretamente em teste manual, mas não foi localizada na documentação pública da Open-Meteo. Confirmar antes de implementar. Alternativa: receber também o texto da busca em `POST /destinations`, refazê-la e localizar o ID no resultado.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, as páginas das rotas de viagem em `docs/api/trips/`, as páginas novas das duas rotas de destinos e o índice [`docs/api/README.md`](../../api/README.md) atualizados. São duas operações a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-04, quadro-resumo, matriz de rastreabilidade e questão Q-01 resolvida.

## Fora deste plano

- Remover o destino de uma viagem: o contrato só permite trocá-lo, como ocorre com o local das paradas.
- Preferências de viagem (RF-16).
