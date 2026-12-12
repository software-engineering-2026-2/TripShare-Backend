# Spec Delta

## Purpose

Permitir que o viajante descubra atrações do destino e identifique quais já fazem parte do planejamento.

## ADDED Requirements

### Requirement: Consultar o feed de um destino da viagem (RF-07)

O sistema MUST permitir ao proprietário autenticado consultar atrações de um destino vinculado à sua viagem.

#### Scenario: Resolver o destino
- **WHEN** o proprietário consulta o feed com uma parada selecionada que pertence à viagem e tem local pesquisável
- **THEN** o sistema usa o local dessa parada
- **AND** quando nenhuma parada é selecionada, usa o destino fixo pesquisável ou, na ausência dele, a única parada com local pesquisável

#### Scenario: Solicitar escolha ou vínculo de destino
- **WHEN** não há destino fixo pesquisável e é preciso escolher entre várias paradas, ou nenhum local da viagem pode ser pesquisado
- **THEN** o sistema retorna `409` e distingue a necessidade de selecionar uma parada da falta de destino pesquisável

#### Scenario: Rejeitar acesso indevido
- **WHEN** a viagem é de outro usuário ou a parada selecionada inexiste ou pertence a outra viagem
- **THEN** o sistema devolve `403` para viagem alheia ou `404` para parada fora do escopo
- **AND** não consulta a fonte externa

### Requirement: Filtrar e identificar atrações do feed (RF-07)

O sistema MUST combinar o filtro de categoria com os interesses salvos da viagem, quando houver, e indicar se cada local aparece no carrinho ou no roteiro.

#### Scenario: Aplicar filtros
- **WHEN** o proprietário informa uma categoria e a viagem possui interesses salvos
- **THEN** o feed devolve locais que pertencem à categoria e correspondem a pelo menos um dos interesses
- **AND** quando a viagem não tem preferências, os interesses não restringem os resultados

#### Scenario: Retornar cartões com dados disponíveis
- **WHEN** a consulta devolve locais
- **THEN** cada card inclui uma referência reutilizável do local, nome e, quando disponíveis, categoria, bairro, foto, horário de funcionamento e duração estimada
- **AND** informa se o mesmo local está em algum carrinho ou dia do roteiro da viagem
- **AND** valores desconhecidos são devolvidos como nulos ou listas vazias, conforme o campo

#### Scenario: Distinguir ausência de resultados de indisponibilidade
- **WHEN** a consulta é bem-sucedida e nenhum local atende aos filtros
- **THEN** o sistema retorna uma lista vazia com `200`
- **AND** se a fonte estiver indisponível e não houver resultado em cache para a mesma consulta, retorna `503`
