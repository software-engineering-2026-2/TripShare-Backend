# Consultar um local pela referência externa

`GET /places/external/{source}/{externalId}` · `operationId: getExternalPlace` · [RF-08](../../especificacao-do-projeto.md#rf-08--consultar-detalhes-de-locais-e-atividades)

Consulta o detalhe a partir de um card do [Feed Explorar](../trips/explore-trip.md). Se o par de origem e identificador já estiver no catálogo, retorna o registro cadastrado com seu `placeId`. Caso contrário, consulta o provedor e retorna `placeId: null` sem cadastrar o local.

[Índice das rotas](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI](../../openapi.yaml)

## Acesso e entrada

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil local ativo. A operação não recebe body.

| Parâmetro de caminho | Regra |
| --- | --- |
| `source` | Valor obrigatório `FOURSQUARE`, com distinção entre maiúsculas e minúsculas. |
| `externalId` | De 1 a 128 caracteres ASCII. São aceitos letras, dígitos, hífen e sublinhado. Use o valor retornado pelo feed. |

## Exemplo de chamada

```bash
curl -i "$BASE_URL/places/external/FOURSQUARE/$EXTERNAL_PLACE_ID" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN"
```

## Resposta de sucesso

`200 OK` usa os mesmos [campos de detalhe](get-place.md#resposta-de-sucesso). Quando o local ainda estiver somente no Foursquare, `placeId` e `estimatedDurationMinutes` vêm como `null`. A resposta inclui os dados disponíveis no acesso atual ao provedor. Os campos opcionais que faltarem, como descrição, foto ou preço, vêm como `null`. Quando a categoria tem um tipo reconhecido, os horários padrão são marcados com `openingHoursEstimated: true`.

A consulta é somente de leitura. Depois de o local ser [adicionado ao carrinho](../trips/add-cart-item.md), o `placeId` retornado é o mesmo que pode ser consultado pela [rota do catálogo](get-place.md). A consulta ao provedor usa cache em memória com até 1.024 entradas e prazo de 15 minutos por entrada, incluindo respostas de local inexistente. Falhas do provedor podem ser consultadas novamente sem esperar esse prazo.

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Unsupported place source` | Origem diferente de `FOURSQUARE`. |
| `400` | `Invalid external place ID` | Identificador externo fora do formato. |
| `401` | Conforme erro de autenticação | Token ausente ou inválido. |
| `403` | `User is suspended` | Perfil suspenso. |
| `404` | `User profile not found` | Identidade autenticada sem perfil local. |
| `404` | `Place not found` | Catálogo sem o par e provedor confirma que o local inexiste. |
| `503` | `External place source unavailable` | Foursquare inacessível, não configurado, com erro na consulta ou resposta inconsistente. |

O filtro valida a autenticação antes de a operação conferir o perfil e, em seguida, os parâmetros. Os erros compartilhados de infraestrutura também se aplicam.

## Implementação e testes

- [PlaceDetailService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/PlaceDetailService.java), [ExternalPlaceClient](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClient.java) e [ExternalPlaceDetails](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/ExternalPlaceDetails.java).
- [PlaceDetailsApiTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/place/PlaceDetailsApiTest.java) cobre prioridade do catálogo, consulta sem cadastro, autorização e erros. [ExternalPlaceClientTest](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/service/ExternalPlaceClientTest.java) cobre limite, expiração e tentativas após falha. [DestinationPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/destination/DestinationPostgresIT.java) cobre o detalhe antes e depois da inclusão no carrinho.
