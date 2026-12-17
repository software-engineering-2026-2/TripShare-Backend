# Plano de implementação — RF-08: detalhes de locais

**Estado:** plano original de referência. O comportamento entregue está no [contrato da API](../../api/places/get-place.md).
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `5fff7fa`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-08--consultar-detalhes-de-locais-e-atividades) · [Visão geral dos planos](../essential-rfs-implementation-plan.md)

## Objetivo

Expor os detalhes de um local, tanto do catálogo quanto de um card do Feed Explorar, indicando os dados ausentes e a origem das informações.

Nenhuma migration é necessária. A V2 já criou as colunas de detalhe de `places` e `place_opening_hours`. Este plano não depende dos outros RFs e pode ser implementado em paralelo.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita. Os códigos são os mesmos da visão geral.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D5 | Contratar os campos Premium do Foursquare? (Q-08) | Não agora. Manter a decisão já adotada no Feed Explorar. | Ver a limitação abaixo. |
| D6 | Estimar a duração da visita por tipo de local? | Não agora: devolver `null` quando o catálogo não tiver o valor. | A equipe precisa aprovar uma duração padrão por `PlaceType`, marcada como estimada. |

**Limitação causada por D5.** Descrição, horários, fotos e preço são [campos Premium](https://docs.foursquare.com/fsq-developers-places/reference/response-fields). Sem eles, a rota de detalhe terá esses campos no contrato, mas `description`, `photoUrl` e `priceLevel` virão `null` para os locais do Foursquare, e os horários serão os estimados por tipo. O RF-08 permite isso ("quando disponíveis"), mas a tela mostrará "Não informado" com frequência.

## Contrato

Duas rotas com a mesma resposta, porque os cards do feed ainda não têm `placeId`:

| Rota | Uso |
| --- | --- |
| `GET /places/{placeId}` | Local já no catálogo: atividade ou carrinho. Não chama serviço externo. |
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

## Tarefas

1. Criar `PlaceDetailResponse`, `PlaceDetailService` e `PlaceController`, exigindo perfil ativo.
2. Criar um repositório para `PlaceOpeningHours`, ordenado por dia e horário de abertura.
3. Reutilizar no detalhe externo a conversão que hoje está em `TripCartService.importPlace` (coordenadas, país, endereço, bairro, categoria e preço), extraindo-a para uso comum.
4. Acrescentar a `GET /trips/{id}/places` os campos `source`, `externalId`, `category`, `neighborhood`, `photoUrl`, `priceLevel` e `estimatedDurationMinutes`. Os horários ficam só no detalhe, para não gerar uma consulta por local.
5. Validar o formato de `externalId` antes da consulta. O cache do `ExternalPlaceClient` não tem limite nem expiração, e a rota nova deixa o cliente escolher a chave. Definir um tamanho máximo para ele nesta entrega.

## Critérios de aceite

- [ ] Um card do feed abre seus detalhes sem criar registro em `places`.
- [ ] O mesmo local, depois de adicionado ao carrinho, devolve `placeId` pelas duas rotas.
- [ ] Horário do catálogo tem prioridade e não vem marcado como estimado.
- [ ] Local sem dados opcionais retorna `200` com `null`, sem valores inventados.
- [ ] Local inexistente retorna `404`, e falha do provedor retorna `503`.
- [ ] `GET /trips/{id}/places` mantém os campos atuais e acrescenta os novos.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, [`docs/api/trips/list-trip-places.md`](../../api/trips/list-trip-places.md), as páginas novas das duas rotas de locais e o índice [`docs/api/README.md`](../../api/README.md) atualizados. São duas operações a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-08, quadro-resumo, matriz de rastreabilidade e questão Q-08 resolvida.

## Fora deste plano

- Exibição do local em mapa, que é do frontend (RF-17).
- Contratação dos campos Premium do Foursquare, salvo mudança em D5.
