# Plano de implementação — RF-17: roteiro no mapa

**Estado:** plano original de referência. O comportamento entregue está no [contrato da API](../../api/days/get-day.md).
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-17--visualizar-roteiro-no-mapa)

## Objetivo

Fornecer os pontos do roteiro de um dia, na ordem da visita, para o frontend exibi-los em um mapa.

A especificação diz que não há rota, mas [`GET /trips/{id}/days/{dayId}`](../../api/days/get-day.md) **já devolve o necessário**: coordenadas da atividade ou, na falta delas, do local, a ordem das visitas e `locationPending` quando não há localização. Faltam definir as linhas de rota e comprovar esse comportamento com testes. Nenhuma migration é necessária.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D15-1 | Qual serviço de mapas será usado? (Q-09) | Escolha do frontend, que desenha o mapa. O backend não depende dela. | Um serviço com chave secreta exigiria uma rota intermediária no backend. |
| D15-2 | As linhas de rota seguem as ruas? | Não nesta entrega. O frontend liga os pontos em linha reta, na ordem da visita. | Seguir as ruas exige um serviço de rotas e uma rota nova no backend para devolver o traçado. |
| D15-3 | O mapa mostra um dia ou a viagem inteira? | Um dia, como na timeline do RF-16. | A viagem inteira exige uma rota que devolva todos os dias, para não fazer uma chamada por dia. |

## Contrato

Nenhuma rota nova. O frontend usa `GET /trips/{id}/days/{dayId}`:

| Elemento do mapa | Origem |
| --- | --- |
| Posição do pino | `latitude` e `longitude` da atividade |
| Número do pino | Ordem em `activities`, começando em 1 |
| Cor por turno | `startsAt`, com os limites definidos no frontend (RF-16) |
| Linha entre pinos | Pontos consecutivos com coordenadas |
| Item "não localizado" | `locationPending: true`; aparece na lista, sem pino |
| Detalhes do ponto | Dados da atividade e, se houver `placeId`, `GET /places/{placeId}` (RF-08) |

**Não usar o campo `position` como número do pino.** Ele serve para desempatar atividades e pode não seguir a ordem dos horários.

## Tarefas

1. Adicionar testes de consulta do dia com três atividades: uma com coordenadas próprias, uma só com as do local e uma sem nenhuma.
2. Descrever em `get-day.md` a origem das coordenadas, `locationPending` e a diferença entre a ordem da lista e `position`.
3. Corrigir a situação do RF-17 na especificação, que hoje afirma que não há rota.

## Critérios de aceite

- [ ] A coordenada da atividade tem prioridade sobre a do local.
- [ ] Sem coordenada própria, a atividade usa a do local.
- [ ] Sem nenhuma das duas, as coordenadas vêm `null` e `locationPending` é `true`.
- [ ] A ordem da lista é a ordem da visita, mesmo quando `position` é diferente.

## Atenção

- Se D15-2 ou D15-3 mudar, este plano deixa de ser só teste e documentação e precisa de contrato próprio.
- Os detalhes de um ponto dependem do RF-08. Até lá, o mapa pode mostrar nome, horário e observações da atividade.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. [`docs/api/days/get-day.md`](../../api/days/get-day.md) e a descrição dos campos em `docs/openapi.yaml` atualizados. Nenhuma operação a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-17, quadro-resumo e matriz de rastreabilidade e a parte de mapas da questão Q-09 resolvida.

## Fora deste plano

- Exibição do mapa, zoom, cores e seleção de pinos, que são do frontend.
- Cálculo do tempo de deslocamento (RF-13).
