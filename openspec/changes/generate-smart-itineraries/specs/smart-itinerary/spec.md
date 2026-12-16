# Spec Delta

## Purpose

Gerar roteiros privados editáveis com base no carrinho, nas restrições de horário e nas estimativas de deslocamento.

## ADDED Requirements

### Requirement: Escolher o escopo da geração

O sistema SHALL aceitar `POST /trips/{id}/days/{dayId}/generate` e `POST /trips/{id}/generate` com `revision` e `confirmReplacement` opcional. A geração aceita proprietário autenticado com perfil ativo.

#### Scenario: Gerar um dia
- **WHEN** o proprietário solicita um dia com itens atribuídos no carrinho
- **THEN** a geração considera esses itens e o roteiro existente daquele dia
- **AND** usa a janela persistida, substituindo os limites enviados em `departureTime` e `returnTime`

#### Scenario: Gerar a viagem
- **WHEN** o proprietário solicita a viagem com itens globais ou vinculados
- **THEN** grupos de itens globais próximos são atribuídos aos dias com menos itens, com desempate pela data mais próxima do início
- **AND** os itens já vinculados mantêm seus dias e só os dias com candidatos do carrinho são regenerados, usando suas janelas salvas

#### Scenario: Entrada inválida ou acesso indevido
- **WHEN** faltam itens no escopo, os horários são inválidos ou a geração da viagem recebe uma janela
- **THEN** responde `400` sem gravar
- **AND** autenticação, propriedade e recursos inexistentes seguem as convenções do roteiro manual

### Requirement: Gerar horários sem sobreposição

O sistema SHALL gerar uma sequência determinística, priorizar restrições viáveis e considerar a duração da visita e o deslocamento estimado entre atividades.

#### Scenario: Atividades com restrições viáveis
- **WHEN** os inícios fixos e janelas são compatíveis
- **THEN** o roteiro reserva os inícios fixos e preenche os intervalos com visitas próximas que caibam
- **AND** visitas e deslocamentos considerados não se sobrepõem

#### Scenario: Inícios fixos incompatíveis
- **WHEN** uma visita não pode iniciar no horário solicitado por conflito
- **THEN** ela usa o próximo horário livre viável, com `CONSTRAINT_VIOLATED`

#### Scenario: Retorno excedido ou encaixe inviável
- **WHEN** a visita termina após o retorno
- **THEN** a resposta inclui `OUTSIDE_DAY_WINDOW`
- **AND** se a visita só puder começar após a meia-noite, ela fica no carrinho do dia com `NOT_SCHEDULED`

#### Scenario: Estimativa ausente
- **WHEN** faltam coordenadas
- **THEN** itens flexíveis sem localização são considerados por último, preservando restrições viáveis, e a perna não estimável tem `travelMinutes: null`, `estimatePending: true` e alerta `ESTIMATE_PENDING`
- **AND** uma estimativa pendente impede tratar o roteiro como validado

### Requirement: Confirmar e persistir o resultado sem perda

O sistema SHALL guardar a geração em uma única transação, avançar a revisão uma vez e retornar `200` com `revision`, `days`, `totals` e `alerts`.

#### Scenario: Roteiro existente ou revisão desatualizada
- **WHEN** a revisão diverge ou um dia afetado já tem roteiro sem confirmação explícita
- **THEN** retorna `409` sem alterar dados
- **AND** identifica a revisão atual ou as datas afetadas, conforme o conflito

#### Scenario: Roteiro salvo
- **WHEN** o cálculo e a gravação terminam com sucesso
- **THEN** cada candidato permanece uma única vez no roteiro ou no carrinho e só os itens agendados são consumidos
- **AND** os totais por dia incluem `visitMinutes`, `travelMinutes` e `pendingEstimates`; os alertas identificam pelo menos código, dia e nome do item

#### Scenario: Falha parcial
- **WHEN** alguma etapa impede a gravação da geração
- **THEN** o roteiro, o carrinho, as janelas e a revisão anteriores são preservados

### Requirement: Permitir ajuste manual do roteiro gerado

O sistema SHALL permitir editar e salvar um dia gerado que contém incompatibilidade de restrição, com aviso confirmável e preservação das validações estruturais.

#### Scenario: Salvar dia com incompatibilidade
- **WHEN** o usuário tenta salvar um dia que ainda contém atividade fora da sua restrição
- **THEN** recebe aviso `CONSTRAINT_VIOLATED` no fluxo de conflito e pode confirmar o salvamento
- **AND** uma restrição estruturalmente inválida continua retornando `400`
