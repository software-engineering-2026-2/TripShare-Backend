# Plano de implementação — RF-13: roteiro inteligente

**Estado:** plano original de referência. O comportamento entregue está no [contrato da API](../../api/days/generate-day.md).
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-13--gerar-roteiro-inteligente-viagem-ou-dia)

## Objetivo

Montar automaticamente o roteiro de um dia ou de toda a viagem a partir do carrinho, ordenando por proximidade e respeitando restrições e horários. Hoje não há algoritmo nem cálculo de deslocamento.

Nenhuma migration é necessária. O banco já guarda a saída e o retorno de cada dia, o deslocamento (`activities.travel_minutes`) e a pendência de estimativa (`activities.estimate_pending`). Este plano deve vir depois do RF-11 e do RF-12: sem eles, o usuário não organiza os itens nem define restrições.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D11-1 | Como estimar os deslocamentos? (Q-09) | Distância em linha reta entre as coordenadas, com velocidade média configurável e resultado marcado como estimativa. Não exige serviço externo, chave nem custo. | Um serviço de rotas é mais preciso, mas traz custo, limite de uso e falhas externas a tratar. |
| D11-2 | O que acontece com as atividades que já estão no dia? | Entram na nova geração junto com os itens do carrinho. Nada é apagado. | Devolvê-las ao carrinho ou mantê-las fixas muda o algoritmo e a confirmação. |
| D11-3 | E se uma atividade só couber depois da meia-noite? | Ela fica no carrinho do dia, com alerta. O banco não guarda um início no dia seguinte. | Não há alternativa sem mudar o modelo de dados. |
| D11-4 | E se duas restrições forem incompatíveis, como dois inícios fixos no mesmo horário? | A segunda atividade é colocada no próximo horário livre, com alerta de restrição violada. O RF pede para não sobrepor nem excluir. | Sobrepor respeita os dois horários, mas contraria o RF. |

## Contrato

| Rota | Uso |
| --- | --- |
| `POST /trips/{id}/days/{dayId}/generate` | Gera um dia com os itens do carrinho desse dia. |
| `POST /trips/{id}/generate` | Distribui os itens globais entre os dias e gera os dias que tiverem itens no carrinho. |

```json
{"revision": 3, "departureTime": "08:00", "returnTime": "20:00", "confirmReplacement": false}
```

`departureTime` e `returnTime` são opcionais e valem somente para a geração de um dia; sem eles, vale a janela salva. A distribuição usa a janela de cada dia.

O sucesso retorna `200` com a nova `revision`, os dias no formato de [consultar um dia](../../api/days/get-day.md), os totais e os alertas:

```json
{
  "revision": 4,
  "days": [],
  "totals": [{"dayId": "50000000-0000-0000-0000-000000000001", "visitMinutes": 240, "travelMinutes": 35, "pendingEstimates": 1}],
  "alerts": [{"code": "ESTIMATE_PENDING", "dayId": "50000000-0000-0000-0000-000000000001", "itemName": "Feira local"}]
}
```

| Alerta | Significado |
| --- | --- |
| `OUTSIDE_DAY_WINDOW` | A atividade termina depois do retorno. |
| `CONSTRAINT_VIOLATED` | Não foi possível respeitar a restrição. |
| `ESTIMATE_PENDING` | Faltam coordenadas para estimar o deslocamento. |
| `NOT_SCHEDULED` | A atividade não coube no dia e ficou no carrinho. |

| Situação | Resposta |
| --- | --- |
| Nenhum item para gerar, ou saída igual ou posterior ao retorno | `400` |
| Viagem de outro usuário | `403` |
| Viagem ou dia inexistente | `404` |
| `revision` desatualizada | `409`, como no salvamento manual |
| Há atividades nos dias afetados e `confirmReplacement` não é `true` | `409` com as datas afetadas; nada muda |

## Regras da geração

1. **Distribuição** (só na viagem toda): agrupar os itens globais por proximidade e atribuir cada grupo ao dia com menos itens. Empate: a data mais próxima do início. Itens que já têm dia não mudam.
2. **Ordem no dia:** posicionar primeiro os inícios fixos; preencher os intervalos com o item mais próximo do anterior que caiba e respeite sua janela.
3. **Horários:** começar na saída e somar a duração de cada visita e o deslocamento até a próxima. Nunca sobrepor.
4. **Sem coordenadas:** colocar por último, sem deslocamento (`travelMinutes` nulo) e com estimativa pendente.
5. **Resultado repetível:** a mesma entrada gera sempre o mesmo roteiro.

## Tarefas

1. Criar o algoritmo em uma classe sem dependência de banco ou HTTP, para testá-lo isoladamente.
2. Criar o cálculo de deslocamento, com a velocidade média em uma propriedade `app.planning.*` validada na inicialização.
3. Criar o serviço de geração, que carrega os itens, chama o algoritmo e grava tudo em uma transação com `ownedTripForUpdate`. Uma falha preserva o roteiro anterior.
4. Avançar a `revision` e remover do carrinho somente os itens agendados.
5. Ajustar `DailyItineraryService`: hoje ele recusa com `400` qualquer atividade que viole sua restrição. Um dia gerado com `CONSTRAINT_VIOLATED` não poderia mais ser salvo pelo usuário. Transformar esse caso em aviso com confirmação.
6. Criar o controller e os DTOs de entrada, resposta e conflito.

## Critérios de aceite

- [ ] Um dia com itens livres é gerado em ordem de proximidade, sem sobreposição e a partir da saída.
- [ ] Inícios fixos e janelas viáveis são respeitados.
- [ ] Restrições incompatíveis e falta de tempo geram alertas, sem excluir itens.
- [ ] Todo item de entrada termina no roteiro ou no carrinho, sem perda nem duplicação.
- [ ] Item sem coordenadas é agendado com estimativa pendente.
- [ ] Roteiro existente só é substituído com confirmação.
- [ ] `revision` desatualizada ou falha no meio da gravação preserva o roteiro anterior (teste com PostgreSQL).
- [ ] A mesma entrada gera o mesmo resultado.
- [ ] Um dia gerado com restrição violada ainda pode ser editado e salvo.

## Atenção

- **É o maior dos RFs pendentes.** Vale entregar em duas etapas: primeiro o roteiro de um dia, depois a distribuição da viagem.
- O RF pede que o roteiro seja salvo como "rascunho privado". Não existe estado de rascunho no modelo: toda viagem já é privada, e o roteiro gerado pode ser editado.
- O limite de tempo da geração depende do `RNF/PER-03`, cujo texto não está no repositório (Q-11). Confirmar com a equipe.
- A estimativa em linha reta ignora ruas, trânsito e meio de transporte. A tela não deve apresentar o dia como validado.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, as páginas novas das duas operações, [`save-days.md`](../../api/days/save-days.md) e o índice [`docs/api/README.md`](../../api/README.md) atualizados. São duas operações a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-13, quadro-resumo e matriz de rastreabilidade e a parte de deslocamentos da questão Q-09 resolvida.

## Fora deste plano

- Desenhar rotas no mapa (RF-17).
- Sugerir locais que o usuário não escolheu.
- Escolher o meio de transporte.
