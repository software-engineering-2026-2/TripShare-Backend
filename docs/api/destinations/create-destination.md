# Salvar destino

`POST /destinations` · `operationId: createDestination` · RF relacionado: [RF-04](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens)

Salva o destino escolhido e devolve o `id` usado como `destinationId` em viagens e paradas. Só é necessária quando a opção da [busca](search-destinations.md) vem com `id` nulo.

[Índice](../README.md) · [Convenções e erros comuns](../conventions.md) · [OpenAPI: CreateDestinationRequest e Destination](../../openapi.yaml)

## Acesso

Exige `Authorization: Bearer <ID_TOKEN_DO_FIREBASE>` e perfil ativo. A ordem das verificações é: token, corpo JSON ilegível, perfil e campos. Um campo com tipo incompatível, como `"latitude": "abc"`, conta como corpo ilegível.

## Destino do provedor

Com `externalId` preenchido, os dados vêm do provedor. Os demais campos são ignorados.

| Campo | Regra |
| --- | --- |
| `source` | Precisa ser `GEONAMES`. |
| `externalId` | Texto só com dígitos, sem zero à esquerda. |

```bash
curl -i -X POST "$BASE_URL/destinations" \
  -H "Authorization: Bearer $FIREBASE_ID_TOKEN" -H 'Content-Type: application/json' \
  --data '{"source":"GEONAMES","externalId":"3462284"}'
```

Se o destino já estiver salvo, a resposta é o registro existente, sem consultar o provedor. Escolhas simultâneas do mesmo destino criam um único registro.

## Destino manual

Com `externalId` ausente, `null` ou em branco, o destino é criado com os dados digitados pelo usuário, sem consultar o provedor. `source` é ignorado e gravado como `MANUAL`.

| Campo | Obrigatório | Regra |
| --- | --- | --- |
| `name` | Sim | Até 120 caracteres, medidos sem os espaços das pontas. |
| `municipality`, `region` | Não | Até 120 caracteres. Em branco, são gravados como `null`. |
| `countryCode` | Sim | Código existente em `countries`, em maiúsculas ou minúsculas. |
| `latitude`, `longitude` | Sim | De -90 a 90 e de -180 a 180. Arredondadas para 6 casas decimais. |

O destino manual aparece somente na busca de quem o criou. Cada chamada cria um registro novo: duplicatas não são evitadas.

```json
{"name": "Vila Nova", "region": "Paraíba", "countryCode": "BR", "latitude": -7.1, "longitude": -35.1}
```

## Resposta de sucesso

`200 OK`, nos dois casos:

```json
{
  "id": "90000000-0000-0000-0000-000000000001",
  "name": "Gramado",
  "municipality": "Gramado",
  "region": "Rio Grande do Sul",
  "countryCode": "BR"
}
```

## Erros

| HTTP | Mensagem literal | Condição |
| --- | --- | --- |
| `400` | `Invalid request body` | Corpo ausente ou ilegível, referência do provedor inválida ou campo inválido de destino manual. |
| `404` | `Destination not found` | Identificador inexistente no provedor, de tipo não aceito, sem os dados obrigatórios ou de país ausente de `countries`. |
| `503` | `External place source unavailable` | Destino ainda não salvo e provedor indisponível. |

Também se aplicam `401`, `403` por suspensão, `404` por perfil inexistente e os [erros compartilhados](../conventions.md#erros-compartilhados). Nos erros, nada é gravado.

## Implementação e testes

- [DestinationController](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/controller/DestinationController.java) → [DestinationService](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/service/DestinationService.java).
- [CreateDestinationRequest](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/CreateDestinationRequest.java), [DestinationResponse](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/dto/DestinationResponse.java) e [Destination](../../../trip.share/src/main/java/ufcg/software/engineering/trip/share/models/Destination.java).
- [DestinationPostgresIT](../../../trip.share/src/test/java/ufcg/software/engineering/trip/share/destination/DestinationPostgresIT.java): dados do provedor, reaproveitamento, destinos manuais, concorrência e ausência de transação durante a consulta externa.
