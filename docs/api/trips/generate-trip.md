# Distribuir itens e gerar roteiros da viagem

`POST /trips/{id}/generate` · `operationId: generateTripItinerary` · RF-13

Exige ID token Firebase, perfil ativo e propriedade da viagem. Envie a revisão atual e, se precisar substituir roteiros, `confirmReplacement: true`. A operação usa as janelas salvas de cada dia.

```json
{"revision":3,"confirmReplacement":false}
```

Distribui grupos de itens globais por proximidade aos dias com menos itens, incluindo nas contagens os itens já atribuídos e as atividades agendadas. Em empate, prefere a data mais próxima do início da viagem. Itens previamente vinculados permanecem nos seus dias e dias sem itens candidatos permanecem como estavam.

O encaixe de visitas com janela, a resposta `200`, os alertas e as regras de gravação seguem a [geração de um dia](../days/generate-day.md). O `409` de substituição lista todas as datas afetadas com roteiro existente. A operação retorna `400` sem itens no carrinho ou se o cliente informar um horário de saída ou retorno. Falhas revertem a geração de todos os dias, inclusive o consumo ou a atribuição de itens.
