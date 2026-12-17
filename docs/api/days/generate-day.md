# Gerar roteiro de um dia

`POST /trips/{id}/days/{dayId}/generate` · `operationId: generateTripDay` · RF-13

Exige ID token Firebase, perfil ativo, propriedade da viagem e UUIDs válidos. Considera os itens do carrinho vinculados ao dia e as atividades já agendadas nesse dia. Cada limite de horário informado substitui o valor salvo correspondente. Omitir ambos preserva a janela. Informe `confirmReplacement: true` para recalcular um roteiro existente.

```json
{"revision":3,"departureTime":"08:00","returnTime":"20:00","confirmReplacement":false}
```

Retorna `200` com a nova `revision`, `days` no [formato do detalhe do dia](get-day.md), `totals` e `alerts`. O cálculo usa distância em linha reta entre visitas e a velocidade média de `app.planning.average-speed-kmh` (padrão 30 km/h, configurável por `APP_PLANNING_AVERAGE_SPEED_KMH`). A primeira visita parte da janela diária sem uma perna de entrada calculada. Os totais por dia indicam `visitMinutes`, `travelMinutes` conhecidos e `pendingEstimates`.

Quando uma visita com janela não encaixa, o gerador tenta ocupar o espaço de outra visita com janela e realocar essa segunda visita. Só adota a nova ordem se ambas couberem em suas janelas até o retorno, incluindo os deslocamentos e preservando os horários das demais visitas.

Os alertas trazem `code`, `dayId` e `itemName`. `OUTSIDE_DAY_WINDOW` indica término após o retorno, `CONSTRAINT_VIOLATED` indica incompatibilidade com o horário pedido, `ESTIMATE_PENDING` indica estimativa ausente e `NOT_SCHEDULED` indica que o item ficou no carrinho do dia. A geração só consome itens agendados. A gravação da janela, roteiro, carrinho e revisão é atômica.

A API devolve `400` para corpo inválido, janela inválida ou dia sem itens no carrinho. `401`, `403` e `404` seguem as [convenções](../conventions.md). Uma revisão desatualizada gera `409` com a revisão atual. Se faltar confirmação, a resposta `409` inclui a revisão atual e `dates` com as datas afetadas.
