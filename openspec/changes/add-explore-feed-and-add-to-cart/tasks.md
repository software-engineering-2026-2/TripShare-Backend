# Tasks

## 1. Feed Explorar (RF-07)

- [x] 1.1 Resolver destino e autorização usando viagem e paradas. Cobrir em testes unitários a precedência, o destino ausente ou ambíguo e a rejeição de parada ou viagem alheia antes da consulta externa.
- [x] 1.2 Consultar o provedor, mapear categorias e interesses e montar cards com a indicação de inclusão por identidade externa. Cobrir em testes unitários filtros combinados, dados ausentes, resultado vazio, falha externa e isolamento da indicação entre viagens.
- [x] 1.3 Expor o GET e conferir parâmetros, respostas e exemplos na página da rota, no índice da API, no OpenAPI e na rastreabilidade do RF-07.

## 2. Inclusão no carrinho e no roteiro (RF-08)

- [x] 2.1 Resolver referências do catálogo e do feed, reusar a identidade externa e validar dia, horário, duração e propriedade. Cobrir em testes unitários os limites, locais indisponíveis e a rejeição de recursos alheios.
- [x] 2.2 Gravar sob a trava da viagem e retornar o total de não alocados. Cobrir em testes unitários as três ramificações, a atualização da revisão na inclusão direta, os conflitos nas duas origens e a confirmação válida ou desatualizada.
- [x] 2.3 Expor o POST e conferir entradas, respostas e exemplos de confirmação na página da rota, no índice da API, no OpenAPI e na rastreabilidade do RF-08.

## 3. Validação final

- [x] 3.1 Executar apenas testes unitários das classes e regressões relevantes, com JUnit e Mockito e dependências externas simuladas. Registrar o resultado e as limitações da verificação de concorrência e do provedor.

A execução Maven selecionou nove classes e concluiu 93 testes unitários sem falhas, erros ou testes ignorados. Os testes de controller usaram MockMvc standalone. PostgreSQL, concorrência real e chamadas ao Foursquare não foram executados.
