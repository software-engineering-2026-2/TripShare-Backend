# Proposal

## Why

O viajante já pode montar um roteiro manual, mas ainda precisa descobrir atrações fora do TripShare e inseri-las individualmente no planejamento. O Feed Explorar e a inclusão no carrinho conectam a descoberta ao roteiro diário.

## What Changes

- Oferecer um feed de locais do destino da viagem, com filtro por categoria, aplicação dos interesses salvos e indicação de locais já adicionados.
- Permitir ao proprietário adicionar um local ao carrinho global, ao carrinho de um dia ou ao roteiro diário, conforme os dados informados.
- Exigir confirmação antes de repetir um local na mesma viagem e devolver o total atualizado de itens não alocados.

## Capabilities

### New Capabilities

- `explore-feed` — descoberta de atrações por destino e identificação das que já fazem parte do planejamento (RF-07).
- `trip-cart` — inclusão de uma atração no carrinho ou no roteiro da viagem (RF-08).

### Modified Capabilities

## Impact

Novas operações HTTP autenticadas, integração com o cliente Foursquare existente e consultas ao catálogo, às paradas, ao carrinho e às atividades. O desenvolvimento incluirá a documentação das novas rotas e validação por testes unitários. As telas e as operações próprias de detalhe de locais, gestão de itens não alocados, restrições, geração inteligente e edição de preferências ficam fora desta proposta.
