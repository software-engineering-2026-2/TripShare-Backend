# Spec Delta

## Purpose

Permitir ao proprietário montar o roteiro manual de cada data da viagem e manter seu planejamento ao ajustar o período.

## ADDED Requirements

### Requirement: Criar e manter os dias da viagem (RF-12)

O sistema MUST manter exatamente um roteiro por data do período inclusivo da viagem, independente das paradas, com horários iniciais de 08:00 e 20:00.

#### Scenario: Criar uma viagem sem paradas
- **WHEN** o proprietário cria uma viagem de 10 a 12 de dezembro
- **THEN** o sistema cria três roteiros vazios com os horários padrão na mesma transação

#### Scenario: Alterar o período
- **WHEN** o proprietário altera as datas e as datas retiradas não têm atividades, itens vinculados nem horários personalizados
- **THEN** o sistema mantém os dias em comum com seus IDs e dados, remove os dias descartáveis e cria os dias adicionados com os padrões

#### Scenario: Preservar o planejamento removido do intervalo
- **WHEN** o novo período exclui um dia com atividades, itens vinculados ou horários personalizados
- **THEN** o sistema retorna conflito com as datas afetadas e mantém o estado anterior

#### Scenario: Editar paradas sobrepostas
- **WHEN** o proprietário cria, edita ou exclui uma parada dentro do período
- **THEN** o roteiro de cada data da viagem mantém sua identidade e seu conteúdo

### Requirement: Consultar e salvar o roteiro manual (RF-12 e RF-13)

O sistema MUST permitir ao proprietário consultar os dias e salvar explicitamente alterações no roteiro, com horário de início, duração, término calculado, ordem e observações. A janela diária deve ser editável.

#### Scenario: Salvar atividades e ajustar a janela
- **WHEN** o proprietário salva atividades manuais ou do catálogo e uma janela válida
- **THEN** a consulta retorna o roteiro salvo em ordem de horário, com desempate pela posição definida pelo proprietário e localização pendente onde faltar coordenada

#### Scenario: Mover entre roteiro e carrinho
- **WHEN** o proprietário salva uma mudança de dia, agenda um item compatível do carrinho ou devolve uma atividade aos não alocados
- **THEN** a operação atualiza origem e destino juntas, preservando os dados pertinentes e sem deixar cópias involuntárias

#### Scenario: Conflitos de horário e dados inválidos
- **WHEN** o proprietário tenta salvar com sobreposição ou fora da janela diária
- **THEN** o sistema apresenta os avisos e só aceita o mesmo conjunto de alterações após confirmação explícita
- **AND** dados inválidos continuam impedindo a gravação mesmo após confirmação

#### Scenario: Limpar roteiro
- **WHEN** o proprietário confirma a limpeza do dia
- **THEN** o sistema remove as atividades e preserva o dia e seus horários de saída e retorno

#### Scenario: Acesso indevido ou falha no salvamento
- **WHEN** o solicitante não é dono, informa um recurso de outra viagem, envia uma revisão desatualizada ou a gravação falha
- **THEN** o sistema rejeita a operação inteira sem alterar a versão salva
