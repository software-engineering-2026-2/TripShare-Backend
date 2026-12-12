# Design

## Context

O catálogo local aceita identidades externas e a viagem pode ter destino fixo ou paradas com locais vinculados. O cliente Foursquare já faz busca e detalhe. A rota `GET /trips/{id}/places` lista locais já usados no planejamento, conforme a API vigente. O delta anterior `list-trip-destination-places` descreve um escopo mais amplo que o implementado.

## Goals / Non-Goals

- Compartilhar a identidade do local entre feed, carrinho e roteiro e preservar a privacidade da viagem.
- Reutilizar as tabelas e a proteção contra edições concorrentes do roteiro, com validação exclusivamente unitária.
- Manter o contrato atual de edição como referência para os avisos de horário. A regra de confirmação de duplicatas desta mudança aplica-se à nova operação.

## Decisions

1. **Consulta** — `GET /trips/{id}/explore` recebe `itineraryId` e `category` opcionais. A categoria usa o ID do provedor. Uma seleção explícita prevalece sobre o destino fixo. Sem seleção, o destino fixo pesquisável prevalece sobre a única parada pesquisável. O vínculo com o catálogo é obrigatório para pesquisar uma parada. Use as coordenadas do local quando disponíveis, ou nome, região quando conhecida e país para a consulta textual. Viagens e paradas seguem a autorização das rotas existentes.
2. **Fonte e filtros** — Usar o `ExternalPlaceClient` e devolver até 50 cards na ordem da busca, com campos disponíveis e sem consultas de detalhe por card. Solicitar em lote os campos suportados pela busca. Manter um mapeamento explícito de IDs do provedor para os sete interesses da V2, com fixtures que cubram o mapeamento. Uma categoria desconhecida pelo mapeamento ainda pode participar do filtro explícito, mas não satisfaz por si só um interesse salvo. Os filtros devem ser aplicados antes da construção dos cards retornados. Duração estimada só aparece quando o catálogo a conhece.
3. **Identidade** — Cada card expõe `source` e `externalId`. O feed compara esse par em lote com os locais usados nos itens e nas atividades da própria viagem. O GET não precisa importar locais. O `POST /trips/{id}/cart-items` aceita `placeId` do catálogo ou o par `source`/`externalId`, junto de `durationMinutes` e dos campos opcionais `dayId`, `startsAt` e `confirmation`. Para o par externo, reutilizar o registro local correspondente ou consultar o detalhe e persistir o local ao aceitar a inclusão. Respeitar a unicidade da identidade externa, inclusive se duas viagens importarem o mesmo local. Ausência confirmada na fonte resulta em `404`. Falha da fonte resulta em `503`.
4. **Gravação** — Autorizar antes de consultar o provedor e manter chamadas externas fora da transação de escrita. Na transação, reutilizar a trava da viagem e revalidar a propriedade e o dia. Consultar duplicidade nas duas tabelas sob essa trava. Inserir em exatamente um destino e obter o contador por `COUNT`. Para inclusão no roteiro, preservar as atividades existentes, usar uma posição livre e avançar a revisão compartilhada pelo editor diário.
5. **Confirmação** — Reusar a semântica do editor diário para sobreposição e horário fora da janela. O `409` da inclusão enumera os motivos aplicáveis e entrega uma confirmação vinculada ao conteúdo da requisição, à revisão e aos conflitos atuais. A nova tentativa recalcula os avisos sob a trava antes de gravar.

## Risks / Trade-offs

- Campos e cobertura variam por categoria e fonte. Representar ausências no contrato e validar o mapeamento com respostas simuladas.
- Filtrar pelo interesse pode produzir menos resultados que o limite da busca. A rota retorna os resultados encontrados e diferencia resposta vazia de indisponibilidade.
- Testes unitários verificam regras, chamadas e efeitos esperados. A execução real do bloqueio no banco e o contrato ao vivo com o Foursquare ficam sem validação de execução nesta entrega.

## Migration Plan

A proposta usa o esquema da V3 e introduz duas operações. A reversão do código retira as operações e preserva os registros gravados no esquema vigente.
