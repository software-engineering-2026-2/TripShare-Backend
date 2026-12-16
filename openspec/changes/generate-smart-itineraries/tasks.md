# Tasks

## 1. Geração diária

- [x] 1.1 Implementar cálculo puro do roteiro diário e estimativa de deslocamento com velocidade validada. Cobrir em testes unitários restrições, encaixe com deslocamentos, determinismo, prazo de retorno, meia-noite e coordenadas ausentes.
- [x] 1.2 Integrar o cálculo ao serviço e expor `POST /trips/{id}/days/{dayId}/generate`. Testar autorização, validação de janela, confirmação, revisão concorrente, consumo seletivo do carrinho e rollback no PostgreSQL. Documentar o contrato no OpenAPI, página da operação e índice.
- [x] 1.3 Ajustar o fluxo manual de aviso e confirmação. Testar edição de roteiro gerado, preservação de `estimatePending` e invalidação de estimativa quando a perna muda. Atualizar o OpenAPI, `get-day.md` e `save-days.md` conforme o contrato entregue.

## 2. Distribuição da viagem

- [x] 2.1 Implementar distribuição dos itens globais e geração de todos os dias afetados na mesma transação. Cobrir agrupamento, desempate, preservação dos itens vinculados e falha de um dia que reverte toda a geração.
- [x] 2.2 Expor `POST /trips/{id}/generate`, verificar totais e alertas por dia, conflito com datas afetadas e rejeição de janela no corpo. Atualizar OpenAPI, referência, índice e rastreabilidade do RF-13, incluindo decisões aprovadas de Q-09.

## 3. Integração

- [x] 3.1 Executar `./mvnw test` e `./mvnw -Pdatabase-it verify` em `trip.share`. Conferir de ponta a ponta que cada candidato permanece no roteiro ou no carrinho após gerar, consultar e editar. Medir o tempo com o volume acordado e a meta de RNF/PER-03 quando confirmada.

A meta e o volume de referência de RNF/PER-03 continuam pendentes de confirmação. As suítes funcional e de integração passaram com PostgreSQL.
