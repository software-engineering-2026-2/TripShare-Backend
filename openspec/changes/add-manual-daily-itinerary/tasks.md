# Tasks

## 1. Migrar o vínculo dos dias para a viagem

- [x] 1.1 Criar a migration V3 para vincular dias à viagem, consolidar duplicatas conforme o design, preservar referências e preencher datas ausentes. Ajustar índices, constraints e gatilhos de período e pertencimento.
- [x] 1.2 Atualizar mapeamentos e consultas de dias, locais e prévia de exclusão. Cobrir exclusão de parada com preservação do roteiro e exclusão de viagem em cascata.
- [x] 1.3 Testar com PostgreSQL o schema novo, o upgrade com atividades e carrinho e o rollback diante de janelas legadas incompatíveis.

## 2. Criar e reconciliar dias

- [x] 2.1 Criar os dias no cadastro e reconciliá-los com as datas no PATCH, na mesma transação. Manter a proteção às paradas fora do período e devolver as datas com planejamento em conflito.
- [x] 2.2 Testar viagem de um dia, extensão, redução, deslocamento do intervalo, preservação de IDs e concorrência entre edição do período e salvamento do roteiro.

## 3. Consultar e salvar o roteiro manual

- [x] 3.1 Expor lista de dias e detalhe do roteiro, com autorização de proprietário, horário final calculado, ordenação estável e indicação de localização pendente.
- [x] 3.2 Implementar salvamento conjunto de horários e atividades, incluindo origens manual, catálogo e carrinho, substituição, remoção, movimentação e devolução aos não alocados.
- [x] 3.3 Implementar validação e confirmação de avisos, rejeição de revisão desatualizada e limpeza confirmada. Testar acessos a recursos alheios, edições concorrentes e rollback de movimentações.

## 4. Documentar e validar

- [x] 4.1 Atualizar OpenAPI, índice e páginas de rotas, guia do banco, dicionário e situação dos RFs. Documentar o novo efeito da exclusão de paradas e a resolução de conflitos de período.
- [x] 4.2 Executar a suíte de API e as integrações PostgreSQL, incluindo as regressões de viagens, paradas e locais. Validar a mudança do OpenSpec em modo estrito.
