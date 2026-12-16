# Plano de implementação — RF-16: timeline e modos de visualização

**Estado:** plano original de referência. O comportamento entregue está no [contrato da API](../../api/days/get-day.md).
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-16--visualizar-roteiro-em-timeline-e-alternar-modos-de-visualização)

## Objetivo

Fornecer os dados para o frontend exibir o dia em uma linha do tempo e alternar entre os modos Planejamento, Dividido e Mapa. A apresentação é do frontend.

No backend, [`GET /trips/{id}/days/{dayId}`](../../api/days/get-day.md) já devolve as atividades em ordem, com início, término e duração. **A única lacuna é a lista de itens não alocados**, usada no modo Planejamento, que será entregue pelo RF-11. Nenhuma migration nem rota própria é necessária.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D14-1 | Quem define os limites de Manhã, Tarde, Noite e Madrugada? | O frontend. A especificação já trata o turno como agrupamento visual. | O backend teria de devolver o turno de cada atividade. |
| D14-2 | O RF-16 pode ser marcado como "Implementado" no backend quando o RF-11 for entregue? | Sim. Não restará lacuna no backend. | A situação continua "Parcial" até o frontend ficar pronto. |

## Contrato

Nenhuma rota nova. Cada modo usa rotas que já existem ou estão previstas em outro RF:

| Modo | Dados | Rota | Situação |
| --- | --- | --- | --- |
| Planejamento | Timeline | `GET /trips/{id}/days/{dayId}` | Pronta |
| Planejamento | Itens não alocados | `GET /trips/{id}/cart-items` | Falta (RF-11) |
| Dividido | Timeline e mapa | `GET /trips/{id}/days/{dayId}` | Pronta |
| Mapa | Pontos do dia | `GET /trips/{id}/days/{dayId}` | Pronta (ver RF-17) |

Para a timeline, o frontend usa de cada atividade `id`, `name`, `startsAt`, `endsAt` e `durationMinutes`. O `id` permite destacar a mesma atividade na timeline e no mapa. Um dia sem atividades retorna `200` com `activities: []`.

## Tarefas

1. Entregar o [RF-11](../RF-11/requisitos.md).
2. Adicionar um teste que consulte um dia com atividades salvas fora de ordem e confirme a ordem cronológica, o término calculado e a lista vazia em um dia sem atividades.
3. Atualizar a situação do RF-16 na especificação, conforme D14-2.

## Critérios de aceite

- [ ] As atividades do dia vêm em ordem de início, com duração e término corretos.
- [ ] Uma atividade que termina depois da meia-noite traz a data seguinte em `endsAt`.
- [ ] Um dia vazio retorna `200` com lista vazia.
- [ ] Os itens não alocados da viagem podem ser consultados pelo RF-11.

## Atenção

O frontend precisa decidir em qual turno aparece uma atividade que atravessa dois deles. O mais simples é usar o horário de início.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. [`docs/api/days/get-day.md`](../../api/days/get-day.md) passa a citar o RF-16. Nenhuma operação a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-16, quadro-resumo e matriz de rastreabilidade.

## Fora deste plano

- Cores, agrupamento por turno, alternância de modos e destaque da seleção, que são do frontend.
- Itens não alocados (RF-11) e mapa (RF-17).
