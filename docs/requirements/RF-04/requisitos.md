# Plano de implementação — RF-04: destino da viagem

**Estado:** implementado. Este documento é o ponto de partida; **vale a [SPEC](SPEC.md) aprovada**, que mudou a ordem da busca (banco primeiro), criou a tabela `countries` e incluiu os destinos manuais (migration V5).
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`, com a migration V4.

[Requisito oficial](../../especificacao-do-projeto.md#rf-04--cadastrar-e-consultar-viagens) · [Visão geral dos planos](../essential-rfs-implementation-plan.md)

## Objetivo

Permitir que o usuário busque, diferencie e escolha o destino da viagem. Também destrava o Feed Explorar (RF-09): hoje nenhuma rota permite cadastrar uma cidade, então o feed só encontra destino em dados de seed.

Este plano não depende dos outros RFs e pode ser implementado em paralelo.

## Modelagem

O usuário escolhe primeiro o **destino**, em geral uma cidade, e a partir dele os **locais** que quer visitar. A V4 já separou os dois conceitos, e nenhuma outra migration é necessária:

```text
destinations (cidades)
 ├── trips.destination_id         destino da viagem, opcional
 ├── itineraries.destination_id   destino da parada, opcional
 └── places.destination_id        cidade do local, opcional
      ├── cart_items.place_id
      └── activities.place_id
```

| Coluna de `destinations` | Obrigatória | Observação |
| --- | --- | --- |
| `source`, `external_id` | Sim | Par único: identifica a cidade no provedor e impede duplicatas. |
| `name` | Sim | |
| `municipality`, `region` | Não | Diferenciam cidades com o mesmo nome. |
| `country_code` | Sim | Duas letras. O nome do país não é gravado. |
| `latitude`, `longitude` | Sim | Usadas na busca do Feed Explorar. |

- O carrinho e as atividades só apontam para `places`. As chaves estrangeiras já impedem uma cidade no carrinho ou uma atração como destino; não é preciso validar isso no código.
- Um local importado pelo carrinho recebe o destino da viagem, se houver. O código já faz isso, mas só terá efeito quando esta entrega permitir definir o destino.

Detalhes em [database.md](../../database.md) e no [dicionário](../../database-dictionary.md#destinations).

## Já decidido

- Um único campo de busca, em vez de caixas de país, estado e cidade.
- O frontend chama o nosso backend, que chama o provedor.
- `destinations` começa vazia e é preenchida conforme os usuários escolhem destinos. Não há carga inicial de cidades.
- O destino da viagem é opcional.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita. Os códigos são os mesmos da visão geral.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D3 | Qual serviço identifica cidades? | Open-Meteo Geocoding (dados GeoNames): sem chave, nomes em português, retorna região, país e coordenadas. | Outro provedor muda somente o cliente HTTP. |
| D4 | Definir o destino cria uma parada automaticamente? (Q-01) | Não. O destino fica em `trips.destination_id`, e o feed já o consulta antes das paradas. | Criar a parada exige regras para quando o período ou o destino mudar. |

**Licença do D3.** A API gratuita da Open-Meteo é restrita a [uso não comercial](https://open-meteo.com/en/terms), com menos de 10.000 chamadas por dia e atribuição CC BY 4.0. Serve ao projeto acadêmico, mas precisa ser revista se o produto virar comercial.

## Fluxo

O usuário digita em um único campo de busca, com um seletor opcional de país. Não há caixas em sequência de país, estado e cidade: muitos destinos não seguem essa divisão, e o usuário teria de saber o estado.

1. A partir de 3 letras, e cerca de 400 ms após a última tecla, o frontend chama `GET /destinations?query=gramado`. Se o usuário continuar digitando, cancela a busca anterior.
2. A API devolve as opções, e o usuário escolhe uma.
3. O frontend chama `POST /destinations` com a opção. A API a grava em `destinations` e devolve o `id`.
4. O frontend envia esse `id` como `destinationId` em `POST /trips` ou nas rotas de paradas.

O frontend nunca chama o provedor diretamente. Assim, trocar de provedor não exige mudar o frontend, a cota é controlada em um só lugar e os dados gravados não vêm do navegador.

O passo 3 separado evita chamar um serviço externo dentro da transação da viagem e atende às **paradas** sem alterar suas rotas, que já aceitam `destinationId`.

## Banco e memória como cache

São dois caches com papéis diferentes:

| | Memória do backend | Tabela `destinations` |
| --- | --- | --- |
| O que guarda | A lista completa de cada busca | Cada destino que alguém escolheu |
| Quando é preenchida | Depois de uma busca no provedor | No `POST /destinations` |
| Duração | Algumas horas, com limite de tamanho; some ao reiniciar | Permanente |
| Para que serve | Não repetir a mesma busca | Não consultar de novo um destino conhecido e servir de reserva |

```text
GET /destinations?query=gramado
  1. busca repetida?          → responde da memória
  2. senão                    → consulta o provedor e guarda na memória
  3. provedor fora do ar?     → responde com os destinos do banco com aquele nome
  4. nada no banco?           → 503

POST /destinations
  1. source + externalId já no banco?  → devolve o id, sem chamar o provedor
  2. senão                             → consulta o provedor, grava e devolve o id
  3. provedor fora do ar?              → 503
```

**Por que a busca não olha o banco primeiro:** ele só conhece os destinos já escolhidos. Se Ana escolheu Gramado, no Rio Grande do Sul, Bruno buscaria "gramado" e não veria a de Santa Catarina. Na escolha isso não acontece, porque o ID identifica exatamente uma cidade.

Regras do cache:

- **Não guardar na memória as respostas de reserva nem os erros.** Senão, uma lista incompleta continuaria aparecendo por horas depois de o provedor voltar.
- **A chave da memória** é a busca normalizada (sem espaços nas pontas e em minúsculas) junto com o país.
- **A busca de reserva respeita o filtro `country`** e ordena por nome, região e município.
- **Os destinos gravados não expiram.** Nome e coordenadas de uma cidade raramente mudam.

## Contrato

**`GET /destinations?query=&country=`** — `query` de 3 a 100 caracteres; `country` é opcional, com duas letras. Retorna até 10 opções; sem resultado, `200` com `[]`.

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

`municipality` é necessário porque região e país nem sempre bastam: a busca por "Gramado" devolve três resultados no Rio Grande do Sul. `country` é só para exibição. Nas respostas de reserva, o backend o obtém a partir de `countryCode`, em português.

**`POST /destinations`** — recebe `source` e `externalId`. Nome e coordenadas enviados pelo cliente são ignorados. Retorna `200` com `id`, `name`, `municipality`, `region` e `countryCode`. Repetir a chamada devolve o mesmo `id`.

**`POST /trips` e `PATCH /trips/{id}`** — aceitam `destinationId`. Ele é opcional, conforme a decisão registrada em Q-01. No PATCH, `null` preserva o destino atual, como nas demais convenções da API.

**Respostas de viagem** — ganham `destination` (`id`, `name`, `municipality`, `region`, `countryCode`) ou `null`.

| Situação | Resposta |
| --- | --- |
| `query` curta ou longa demais, `country` inválido ou `source` não suportado | `400` |
| Destino inexistente no provedor ou `destinationId` inexistente | `404` com `Destination not found`; a viagem não é salva |
| Provedor indisponível e nada no banco | `503` com `External place source unavailable` |

## Tarefas

1. Criar `DestinationClient`, seguindo o padrão de `ExternalPlaceClient` (`HttpClient`, timeout configurável e `ExternalPlaceException`). Buscar com `language=pt` e manter **um único** `HttpClient`: reutilizar a conexão reduziu a chamada de 0,85 s para 0,20 s em teste.
2. Filtrar os resultados por tipo: cidades e povoados (`PPL*`) e ilhas (`ISL`). Pedir ao provedor mais do que as 10 opções exibidas, porque aeroportos, montanhas e clubes também aparecem e são descartados.
3. Guardar as buscas em memória, com tamanho máximo, validade de algumas horas e as regras da seção de cache.
4. Criar `DestinationService` e `DestinationController`, exigindo perfil ativo. Acrescentar a `DestinationRepository` a busca por `source` + `externalId`, a busca por nome e uma inserção com `ON CONFLICT DO NOTHING`, no modelo de `PlaceRepository.insertExternalPlace`.
5. Adicionar o destino a `Trip.create`, `Trip.update`, `CreateTripRequest`, `UpdateTripRequest`, `TripResponse` e `TripService`.
6. Carregar o destino junto com a lista em `TripRepository.findByUserId` (`@EntityGraph`), para não fazer uma consulta por viagem.
7. Adicionar um teste do feed com uma viagem criada pela API, com destino e sem paradas.

## Critérios de aceite

- [ ] Busca com menos de 3 letras retorna `400`, sem chamar o provedor.
- [ ] Busca repetida não chama o provedor de novo.
- [ ] Escolher um destino já gravado não chama o provedor e funciona com ele fora do ar.
- [ ] Com o provedor fora do ar, a busca devolve os destinos gravados com aquele nome e, sem nenhum, `503`.
- [ ] Depois que o provedor volta, a mesma busca devolve a lista completa.
- [ ] Com uma "Gramado" já gravada, a busca continua devolvendo todas as outras.
- [ ] Nome ambíguo devolve várias opções distinguíveis por município, região e país.
- [ ] Um local importado pelo carrinho de uma viagem com destino fica ligado a esse destino.
- [ ] Viagem criada com destino o devolve na criação, na consulta, na lista e na edição.
- [ ] Destino inexistente não cria viagem.
- [ ] Viagem sem destino continua funcionando, inclusive com o provedor fora do ar.
- [ ] Trocar o destino preserva paradas, carrinho e roteiro.
- [ ] Importações simultâneas do mesmo destino geram um único registro em `destinations` (teste com PostgreSQL; a instrução usa `ON CONFLICT`).
- [ ] Um usuário novo chega ao Feed Explorar usando somente a API, sem seed.

## Atenção

- **A lista de reserva pode estar incompleta**, e a resposta não avisa. O usuário pode não encontrar a cidade que procura enquanto o provedor estiver fora do ar; nesse caso, ele cria a viagem sem destino e o define depois.
- **A busca de reserva no banco diferencia acentos**, ao contrário do provedor: "sao paulo" não encontra "São Paulo". É aceitável para uma reserva.
- A consulta por ID (`/v1/get?id=`) respondeu corretamente em teste manual, mas não foi localizada na documentação pública da Open-Meteo. Confirmar antes de implementar. Alternativa: receber também o texto da busca em `POST /destinations`, refazê-la e localizar o ID no resultado.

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

- Remover o destino de uma viagem: o contrato só permite trocá-lo, como ocorre com o destino das paradas.
- Preferências de viagem (fora do escopo do Plano B).
