# Design

## Context

A V2 guarda os dias em `itinerary_days`, com unicidade por parada e data. As paradas podem se sobrepor ou deixar datas sem cobertura. Os gatilhos atuais só permitem dias dentro da parada e paradas dentro da viagem.

## Goals / Non-Goals

**Objetivos:** garantir um roteiro privado por data, preservar o planejamento nas mudanças de período e salvar alterações em uma única transação.

**Fora do escopo:** geração inteligente, feed, apresentação de mapa ou timeline e API geral do carrinho.

## Decisions

1. **O dia pertence à viagem.** Propor uma V3 que vincule `itinerary_days` diretamente à viagem e imponha unicidade por viagem e data. A parada continua sendo um destino com período próprio. Criar, editar ou excluir paradas não altera os dias do roteiro compartilhado pela viagem. Atualizar os gatilhos de período e de pertencimento do carrinho, os mapeamentos, a consulta de locais e a prévia de exclusão para refletir a nova relação. A exclusão confirmada da viagem continua removendo seu planejamento.
2. **Migração sem descarte.** Determinar a viagem de cada dia existente pela parada e preservar os IDs que não precisem ser consolidados. Para dias duplicados com os mesmos horários, escolher um ID canônico de forma determinística, transferir atividades e itens do carrinho e só então remover as linhas duplicadas. Se houver horários diferentes, abortar a migração com a viagem e a data do conflito, para resolução prévia. Preencher datas ausentes com os padrões. Cobrir o caminho V1 → V2 → V3 e o upgrade de V2 com dados.
3. **Reconciliação por data civil.** Na criação, inserir todas as datas inclusivas. No PATCH, manter identidade, horários e atividades dos dias que continuam no intervalo. Criar os dias novos com 08:00/20:00. Remover apenas dias sem atividades, sem itens do carrinho vinculados e sem horários personalizados. Havendo conflito, devolver `409` com as datas afetadas e preservar a viagem inteira. Manter a regra vigente de rejeitar paradas fora do novo período. Na transação, validar primeiro, remover dias descartáveis antes de reduzir o intervalo e inserir novos dias depois de atualizar o período.
4. **Salvar mudanças como conjunto.** Propor consulta dos dias e detalhe do dia por viagem, e um comando de salvamento que aceite alterações nos dias afetados em conjunto. O comando cobre inclusão manual ou por catálogo, consumo de item do carrinho, substituição, edição, remoção, mudança de dia e devolução ao carrinho. Calcular o término sem truncar a passagem de dia. Usar horário como ordem principal e posição explícita no empate. Manter localização e demais metadados na ida e volta ao carrinho, acrescentando armazenamento na V3 se preciso. Limpar o dia exige confirmação e preserva sua janela diária.
5. **Validação e concorrência.** Erros de entrada como duração inválida, coordenadas incompletas e saída igual ou posterior ao retorno impedem o salvamento. Detectar sobreposição e extrapolação da janela no estado final. Para aceitar avisos, confirmar o conjunto apresentado para a mesma revisão e conteúdo. Serializar alterações pelo registro da viagem e rejeitar revisões desatualizadas com `409` para evitar sobrescrever edições. Validar propriedade e pertencimento de todos os IDs antes de gravar. Alterações entre dias e carrinho fazem parte da mesma transação.

## Risks / Trade-offs

- **Mudança no efeito de excluir uma parada.** Na V2, excluir uma parada exclui seus dias e atividades. A proposta passa a preservá-los, pois o roteiro pertence à viagem. Atualizar esse contrato e seus testes junto com a migração.
- Consolidar datas pode revelar sobreposições já existentes. A migração preserva essas atividades, e a API sinaliza os conflitos ao consultar e ao salvar.
- Planejamento em datas removidas exige ação explícita do proprietário. O sistema não desloca atividades automaticamente.
