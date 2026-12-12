# Spec Delta

## Purpose

Permitir ao viajante incluir uma atração no planejamento com o nível de definição de que já dispõe.

## ADDED Requirements

### Requirement: Adicionar uma atração à viagem (RF-08)

O sistema MUST permitir ao proprietário autenticado adicionar um local do catálogo ou do Feed Explorar com duração confirmada de 1 a 1440 minutos.

#### Scenario: Adicionar ao carrinho global
- **WHEN** o proprietário informa o local e a duração sem dia nem horário
- **THEN** o sistema cria um item sem dia no carrinho global e retorna `201` com o item e o total atualizado de não alocados

#### Scenario: Adicionar ao carrinho do dia
- **WHEN** o proprietário também seleciona um dia da viagem e deixa o horário vazio
- **THEN** o sistema cria um item associado ao dia e retorna `201` com o item e o total atualizado de não alocados

#### Scenario: Incluir diretamente no roteiro
- **WHEN** o proprietário informa um dia da viagem e um horário de início válido
- **THEN** o sistema inclui a visita no roteiro do dia, preserva as atividades existentes e atualiza a revisão do roteiro
- **AND** retorna `201` com a atividade, a revisão atualizada e o total de não alocados, que permanece igual

#### Scenario: Impedir inclusão inválida
- **WHEN** falta a duração, ela está fora do intervalo, a referência é inválida ou há horário sem dia
- **THEN** o sistema rejeita a inclusão com `400`
- **AND** retorna `404` se o local não existir ou se o dia informado não estiver na viagem
- **AND** preserva o planejamento em caso de erro

#### Scenario: Autorizar a viagem antes de gravar
- **WHEN** o solicitante não tem autenticação válida ou a viagem pertence a outro usuário
- **THEN** o sistema devolve `401` ou `403`, respectivamente, sem gravar dados

### Requirement: Confirmar duplicatas e avisos do roteiro (RF-08)

O sistema MUST exigir confirmação explícita quando o mesmo local já estiver no carrinho ou no roteiro da viagem ou quando a inclusão direta gerar aviso de sobreposição ou horário fora da janela do dia.

#### Scenario: Encontrar local já adicionado em qualquer dia ou no carrinho global
- **WHEN** uma inclusão sem confirmação encontra o local em qualquer carrinho ou atividade da mesma viagem
- **THEN** o sistema devolve `409` com o aviso de duplicidade e preserva o planejamento
- **AND** permite repetir o mesmo comando com a confirmação retornada para adicionar outra visita

#### Scenario: Confirmar avisos atuais
- **WHEN** a inclusão direta gera sobreposição, extrapola a janela diária ou reúne esses avisos com duplicidade
- **THEN** o sistema devolve `409` com os avisos aplicáveis e um valor de confirmação
- **AND** uma nova tentativa só aceita os avisos se a confirmação corresponder ao comando e ao estado atual do planejamento

#### Scenario: Receber inclusões concorrentes sem confirmação
- **WHEN** duas inclusões simultâneas e sem confirmação tentam adicionar um local ainda ausente da mesma viagem
- **THEN** no máximo uma inclusão é criada e a outra recebe o conflito de duplicidade

#### Scenario: Adicionar local usado em outra viagem
- **WHEN** o local aparece somente no planejamento de outra viagem
- **THEN** a operação não exige confirmação de duplicidade
