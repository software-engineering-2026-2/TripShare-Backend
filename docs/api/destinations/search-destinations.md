# Buscar destinos

`GET /destinations` · `operationId: searchDestinations` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Busca cidades e outras localidades pelo nome, para o usuário escolher o destino de uma viagem ou parada.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [Salvar a escolha](create-destination.md) · [OpenAPI: DestinationOption](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil ativo. O perfil é verificado **antes** dos parâmetros.

| Parâmetro | Obrigatório | Regra |
| --- | --- | --- |
| `query` | Sim | De 3 a 100 caracteres, medidos sem os espaços das pontas. |
| `country` | Não | Código de país com duas letras, em maiúsculas ou minúsculas. Vazio equivale a não informado. Um código inexistente devolve lista vazia. |
| `more` | Não | `true` ou `false`, sem diferenciar maiúsculas. Ausente ou vazio vale `false`. |

## De onde vêm as opções

1. Com `more=false`, a busca usa os **destinos já salvos** cujo nome começa com o texto. Maiúsculas são ignoradas e acentos são diferenciados. Se houver algum, a resposta traz só eles, em ordem de nome, região e município.
2. Sem nenhum destino salvo, ou com `more=true`, a busca usa o provedor, o Open-Meteo Geocoding (dados GeoNames).

Uma cidade salva pode ter homônimas que ainda não foram salvas. Por isso, ofereça ao usuário a ação "buscar mais opções", que repete a chamada com `more=true`.

Regras das opções do provedor:

- São aceitos cidades, povoados, municípios, estados, países, ilhas e arquipélagos. Bairros, aeroportos e outros tipos são descartados. Como o provedor devolve até 10 resultados, a lista pode ter menos de 10 opções.
- Alguns bairros aparecem, porque o provedor os classifica como povoado.
- A lista fica em memória por 6 horas, com até 1.000 buscas. Listas vazias e falhas não são guardadas.

Um [destino manual](create-destination.md#destino-manual) só aparece na busca de quem o criou.

## Exemplo

```bash
curl -G "$BASE_URL/destinations" -H "Authorization: Bearer $FIREBASE_ID_TOKEN" \
  --data-urlencode "query=gramado" --data-urlencode "country=BR"
```

`200 OK`, com até 10 opções, ou `[]`:

```json
[
  {
    "id": null,
    "source": "GEONAMES",
    "externalId": "3462284",
    "name": "Gramado",
    "municipality": "Gramado",
    "region": "Rio Grande do Sul",
    "country": "Brazil",
    "countryCode": "BR",
    "latitude": -29.37861,
    "longitude": -50.87389
  }
]
```

| Campo | Significado |
| --- | --- |
| `id` | UUID do destino, se já estiver salvo. **Use-o diretamente, sem chamar `POST /destinations`.** `null` indica que ele ainda precisa ser salvo. |
| `source`, `externalId` | Origem e identificador. Envie os dois ao salvar. Em destinos manuais, `source` é `MANUAL` e `externalId` é `null`. |
| `municipality`, `region` | Diferenciam localidades com o mesmo nome. `null` quando desconhecidos. |
| `country` | Nome do país em inglês, vindo da tabela `countries`. |

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid search parameters` | `query`, `country` ou `more` inválido. |
| `503` | `External place source unavailable` | O provedor é necessário e não respondeu em 5 segundos ou falhou. Buscas atendidas pelo banco ou pela memória continuam funcionando. |

Também se aplicam `401`, `403` por suspensão, `404` por perfil inexistente e os [erros compartilhados](../conventions.md#erros-compartilhados).

## Atribuição

O uso gratuito do Open-Meteo é restrito a [fins não comerciais](https://open-meteo.com/en/terms) e exige atribuição (CC BY 4.0), que deve ser exibida pelo frontend.

## Implementação e testes

- [DestinationController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/DestinationController.java) → [DestinationService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/DestinationService.java) → [DestinationClient](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/DestinationClient.java) e [SearchCache](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/utils/SearchCache.java).
- [DestinationPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/destination/DestinationPostgresIT.java): parâmetros, ordem das fontes, memória, filtros e acesso.
- [DestinationClientTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/service/DestinationClientTest.java) e [SearchCacheTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/service/utils/SearchCacheTest.java): tipos aceitos, falhas, tempo limite, validade e buscas simultâneas.
