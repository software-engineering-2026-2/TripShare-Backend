# Design

## Context

`CartItemRepository` e `TimeConstraint` já representam os insumos. A revisão e o bloqueio de proprietário em `DailyItineraryService` protegem o roteiro. `Activity` persiste `travel_minutes` e `estimate_pending`. O início é uma hora local associada ao dia e o término é calculado.

## Goals / Non-Goals

**Objetivos.** Calcular separadamente da persistência, gerar primeiro por dia e depois por viagem, preservar dados e permitir edição do resultado.

**Fora do escopo.** Recomendar atrações ou meios de transporte, gerar traçados de mapa e introduzir um estado de publicação. A proposta trata o roteiro privado editável como rascunho.

## Decisions

- Algoritmo puro recebe janelas, itens, restrições e coordenadas efetivas. Usa distância geodésica entre visitas, velocidade positiva em `app.planning.*` e minutos arredondados para cima. A primeira visita usa a saída como referência temporal e a estimativa cobre pernas entre visitas. A projeção de retorno considera as pernas conhecidas e marca as desconhecidas. Tempos estimados não equivalem a trajetos viários.
- Agrupar os itens globais por proximidade, atribuir grupos atualizando a carga do dia a cada grupo e usar data e identificador como desempates estáveis. Fixar os inícios viáveis antes de preencher lacunas. Testar o deslocamento de entrada e de saída antes de encaixar uma visita entre duas já posicionadas. Ordenar itens flexíveis sem localização por último.
- Sob `ownedTripForUpdate`, verificar revisão, determinar dias afetados, exigir confirmação pela presença de atividades e persistir o plano em transação. Usar identidade estável das atividades reaproveitadas e preservar os dados das que precisarem voltar ao carrinho. Atualizar a janela do dia quando enviada e consumir apenas os itens agendados.
- Reutilizar `DailyItineraryResponse.Day` e separar totais e alertas na resposta de geração. Derivar avisos que ainda se aplicam na consulta a partir do roteiro salvo. O salvamento manual passa a confirmar `CONSTRAINT_VIOLATED` pelo fluxo existente de avisos, preservando os erros estruturais. Mudanças que invalidam a perna estimada limpam o tempo desatualizado e registram a pendência.
- As recomendações D11-1 a D11-4 estão refletidas no delta para aprovação. Em especial, incluir atividades existentes no cálculo, retornar ao carrinho do dia uma atividade inviável e sinalizar incompatibilidades sem sobrepor visitas. Os grupos localizados partem de um UUID estável e incorporam os vizinhos mais próximos, com tamanho proporcional aos itens e dias restantes. Itens sem coordenadas formam grupos unitários. A janela de retorno é comparada ao término das visitas, já considerando as pernas entre elas. O roteiro privado editável é o rascunho. A implementação usa durações válidas já exigidas no banco; se o produto precisar aceitar duração desconhecida, aprovar valor provisório e sua indicação antes de ampliar o contrato.

## Risks / Trade-offs

- `DailyItineraryService` hoje responde `400` ao violar uma restrição. A mudança para aviso confirmável altera um comportamento de API e requer validação pelos consumidores.
- A estimativa em linha reta ignora vias e tráfego. Expor pendências e manter a edição disponível.
- O tempo de cálculo afeta a duração do bloqueio da viagem. Validar com volumes representativos e confirmar a meta de `RNF/PER-03` (Q-11), cujo texto está ausente.
- A busca de locais e V6 presentes no workspace são trabalho à parte. Se a limpeza explícita de coordenadas integrar a base antes da geração, respeitar essa semântica ao resolver a localização efetiva.

## Migration Plan

O esquema atual guarda o resultado. Implantar a aplicação com a propriedade de velocidade validada. Uma reversão das rotas preserva o roteiro salvo, mas requer atenção à edição em versões anteriores, que rejeitam restrições incompatíveis.
