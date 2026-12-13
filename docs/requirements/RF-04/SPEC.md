# SPEC — RF-04: destino da viagem
Versão: v4 | Status: APROVADA

## Objetivo
Permitir que o usuário busque uma cidade pelo nome, escolha a correta entre as opções e a defina como destino da viagem. Hoje nenhuma rota busca ou cadastra cidades, e por isso um usuário novo não consegue usar o Feed Explorar.

## Contexto
Os IDs `RF-xx` e `RNF-xx` abaixo valem somente dentro desta SPEC. A task corresponde ao requisito de produto "RF-04 — Cadastrar e consultar viagens", citado aqui sempre como "RF-04 de produto".

**Termos:**
- **Destino:** onde a viagem ou a parada acontece, em geral uma cidade. É gravado na tabela `destinations`.
- **Provedor:** serviço externo que identifica localidades: Open-Meteo Geocoding, com dados GeoNames e consulta em português. O uso gratuito é restrito a fins não comerciais, e a atribuição exigida pela licença é exibida pelo frontend.
- **Provedor indisponível:** falha de conexão, tempo esgotado, resposta ilegível ou resposta HTTP diferente de 200, com uma exceção: na consulta por identificador, o provedor responde HTTP 400 quando o identificador não existe, e isso significa "não encontrado". Uma resposta válida sem resultados também não é indisponibilidade.
- **Memória:** cache dentro do processo do backend, único para todos os usuários e perdido ao reiniciar.
- **Destino salvo:** registro que já existe em `destinations`.
- **Destino manual:** destino cadastrado sem identificador do provedor, com os dados digitados pelo usuário. Só aparece na busca de quem o criou.

**O que já existe no banco.** A tabela `destinations` não tem carga inicial; ela é preenchida conforme os usuários escolhem destinos.

| Coluna de `destinations` | Obrigatória hoje |
| --- | --- |
| `id` (UUID) | Sim |
| `source` e `external_id` (textos sem limite de tamanho; o par é único) | Sim |
| `name` (texto sem limite de tamanho) | Sim |
| `municipality`, `region` (textos sem limite de tamanho) | Não |
| `country_code` (duas letras maiúsculas) | Sim |
| `latitude`, `longitude` (6 casas decimais) | Sim |

Essas colunas comportam os dados do provedor. A viagem (`trips.destination_id`), a parada (`itineraries.destination_id`) e o local (`places.destination_id`) têm ligação opcional com `destinations`. Um destino usado por uma viagem não pode ser apagado. Não existe tabela de países.

**O que já existe na API:**
- Todas as rotas exigem um ID token do Firebase. Token ausente ou inválido retorna `401`, antes de qualquer outra verificação.
- "Perfil ativo" significa que o usuário do token tem cadastro e não está suspenso. Sem cadastro, a resposta é `404` com `User profile not found`; suspenso, `403` com `User is suspended`.
- Os erros usam o formato `{"status": <código HTTP>, "message": "<mensagem>"}`. Corpo JSON ilegível ou fora das validações retorna `400` com `Invalid request body`, inclusive UUID malformado no corpo. Campos desconhecidos são ignorados.
- `POST /trips`, `PATCH /trips/{id}`, `GET /trips` e `GET /trips/{id}` existem e não recebem nem devolvem o destino. No PATCH, campo ausente ou `null` preserva o valor atual.
- As rotas de paradas já aceitam `destinationId` e retornam `404` com `Destination not found` se ele não existir.
- O Feed Explorar (`GET /trips/{id}/explore`) já usa o destino da viagem, se houver, antes dos destinos das paradas. Sem nenhum destino, retorna `409`.
- Ao adicionar ao carrinho um local que ainda não está no catálogo, o backend já grava nele o destino da viagem, se houver.

**Como o frontend usará as rotas:**
1. O usuário digita em um único campo, com um seletor opcional de país. O frontend chama `GET /destinations`.
2. Se a cidade não estiver na lista, o usuário clica em "buscar mais opções", e o frontend repete a chamada com `more=true`.
3. O usuário escolhe uma opção. Se ela tiver `id`, já está salva, e o frontend usa esse `id` diretamente. Se `id` for `null`, o frontend chama `POST /destinations` e usa o `id` recebido. Assim, cada destino do provedor é salvo uma única vez, por quem o escolher primeiro.
4. O `id` é enviado ao criar a viagem ou a parada.
5. Se a cidade não existir nem no provedor, o usuário pode cadastrá-la manualmente. O frontend pede que ele digite todos os dados obrigatórios de RF-12, inclusive as coordenadas.

O frontend nunca chama o provedor.

## Requisitos funcionais
- RF-01: `GET /destinations` busca destinos por nome. Parâmetros:
  - `query`: obrigatório, de 3 a 100 caracteres, medidos depois de remover os espaços das pontas.
  - `country`: opcional, código de país de duas letras, em maiúsculas ou minúsculas. Vazio equivale a não informado. Um código que não existe em `countries` (RF-13) resulta em lista vazia, sem consultar o provedor. O país é enviado ao provedor como filtro da consulta, de modo que os 10 resultados pedidos já são dele.
  - `more`: opcional, `true` ou `false`, sem diferenciar maiúsculas; ausente ou vazio vale `false` (RF-04). Qualquer outro valor é inválido.

  Retorna `200` com uma lista de até 10 opções, ou `[]` se não houver resultado. Cada opção tem `id` (`null` se o destino não estiver salvo), `source`, `externalId`, `name`, `municipality`, `region`, `country` (nome em inglês, conforme RF-13), `countryCode`, `latitude` e `longitude`. `municipality`, `region` e `externalId` são `null` quando não existem. Parâmetro inválido retorna `400` com `Invalid search parameters`.
  Critério de aceite: uma busca válida retorna todos os campos listados; `query` ausente, com 2 ou com 101 caracteres, só com espaços, `country` como `BRA` ou `12`, ou `more` como `1`, retorna `400` com essa mensagem, sem consultar o provedor; `country=BR` chega ao provedor como filtro; `country=br` equivale a `country=BR`; `country=` equivale a não informar; `country=ZZ` retorna `200` com `[]`, inclusive com o provedor indisponível; `more=` e `more=TRUE` são aceitos.

- RF-02: Das localidades devolvidas pelo provedor, são aceitas as que correspondem a um município ou a algo maior, as cidades, os povoados e as ilhas. Pelos tipos GeoNames: os iniciados por `PPL`, exceto `PPLX` (bairro); `ISL` e `ISLS` (ilha e arquipélago); `ADM1` e `ADM2` (estado e município); e os iniciados por `PCL` (país). Os demais são descartados, assim como opções sem país, sem coordenadas ou com país ausente de `countries`. O backend pede 10 resultados ao provedor; com descartes, a lista pode ter menos de 10. `municipality` vem do campo `admin2`, e `region`, do campo `admin1`.
  Critério de aceite: com o provedor simulado devolvendo uma cidade, um bairro (`PPLX`), um aeroporto, uma ilha, um arquipélago, um município (`ADM2`), um estado (`ADM1`), um país e uma cidade sem coordenadas, a resposta traz, na ordem do provedor, todos menos o bairro, o aeroporto e a cidade sem coordenadas; o provedor é consultado com o limite de 10.

- RF-03: A lista aceita de cada consulta ao provedor fica na memória por 6 horas, contadas da gravação, e uma busca igual nesse período não o consulta de novo. Duas buscas são iguais quando têm o mesmo país e o mesmo texto, sem considerar espaços nas pontas nem diferença entre maiúsculas e minúsculas. A memória guarda até 1.000 buscas; ao passar disso, alguma entrada é descartada, sem regra definida de qual. Listas vazias e erros não são guardados, e uma entrada vencida nunca é usada. Buscas iguais e simultâneas fazem uma única consulta ao provedor, e todas recebem o mesmo resultado dela, inclusive lista vazia ou falha. O parâmetro `more` não diferencia as entradas.
  Critério de aceite: com `more=true`, buscar `gramado` e depois ` GRAMADO ` consulta o provedor uma vez; com e sem `country=BR`, duas vezes; depois de 6 horas, consulta de novo; uma busca sem resultados repetida consulta duas vezes; 10 buscas iguais simultâneas consultam uma vez; após 1.001 buscas diferentes, há no máximo 1.000 guardadas.

- RF-04: A busca usa primeiro o banco e só depois o provedor:
  - **Com `more=false`:** procura, entre os destinos salvos, os que têm nome iniciado pelo texto buscado, respeitando `country`. São considerados os destinos de qualquer `source`, mas, dos manuais, somente os criados pelo usuário que faz a busca. Diferenças entre maiúsculas e minúsculas são ignoradas; acentos são diferenciados; `%` e `_` são caracteres comuns. Se houver algum, devolve até 10, ordenados por nome, região e município, com os nulos no fim e desempate por `id`, segundo a ordenação de texto padrão do banco, sem consultar o provedor. Se não houver nenhum, consulta a memória e depois o provedor.
  - **Com `more=true`:** ignora a busca por nome no banco e consulta a memória e depois o provedor.

  Nas opções vindas do provedor ou da memória, `id` é preenchido se o destino já estiver salvo no momento da resposta. Se o provedor for necessário e estiver indisponível, retorna `503` com `External place source unavailable`.
  Critério de aceite: com a Gramado do Rio Grande do Sul salva, buscar `gram` devolve somente ela, com `id`, sem consultar o provedor; a mesma busca com `more=true` devolve as opções do provedor, com `id` preenchido somente nela; sem nenhum destino salvo com aquele início, a busca consulta o provedor mesmo com `more=false`; com o provedor indisponível, a busca atendida pelo banco ou pela memória retorna `200`, e a que precisa do provedor, `503`; depois que uma opção é salva, repetir a busca atendida pela memória a devolve com `id`; um destino manual aparece na busca de quem o criou, não aparece na de outro usuário e não impede que a busca desse outro usuário consulte o provedor.

- RF-05: `POST /destinations` com `externalId` preenchido salva uma localidade do provedor. `source` precisa ser `GEONAMES`, e `externalId` é um texto só com dígitos, sem zero à esquerda. Os dados gravados vêm do provedor, consultado pelo identificador; os outros campos enviados são ignorados. Retorna `200` com `id`, `name`, `municipality`, `region` e `countryCode`.
  Critério de aceite: enviar uma opção válida cria uma linha com os dados do provedor, mesmo que o corpo traga outro nome e outras coordenadas; `source` ausente ou diferente, ou `externalId` como `abc`, ` 123` ou `0123`, retorna `400` com `Invalid request body`, sem consultar o provedor; identificador inexistente no provedor, de tipo não aceito em RF-02, sem os dados obrigatórios ou de país ausente de `countries` retorna `404` com `Destination not found`; nesses erros, nada é gravado.

- RF-06: Se o destino do provedor já estiver salvo, `POST /destinations` devolve o registro existente, sem consultar o provedor nem alterar o registro. Se não estiver salvo e o provedor estiver indisponível, retorna `503` com `External place source unavailable`. Esta rota não usa a memória da busca.
  Critério de aceite: repetir a chamada devolve o mesmo `id`, sem nova consulta ao provedor, inclusive com ele indisponível; para um destino não salvo, com o provedor indisponível, retorna `503` e nada é gravado.

- RF-07: `POST /trips` aceita `destinationId`, opcional. Se informado, precisa existir em `destinations`. Criar a viagem com destino não cria parada. Se o período também for inválido, o erro de período é devolvido primeiro.
  Critério de aceite: com um destino existente, retorna `201`, a viagem fica ligada a ele e nenhuma parada é criada; com um UUID inexistente, retorna `404` com `Destination not found` e a viagem não é criada; com término anterior ao início e UUID inexistente, retorna o erro de período; sem `destinationId` ou com `null`, retorna `201` e a viagem fica sem destino, inclusive com o provedor indisponível.

- RF-08: `PATCH /trips/{id}` aceita `destinationId` para definir ou trocar o destino. Ausente ou `null` preserva o atual. A troca não altera paradas, carrinho, roteiro nem o destino dos locais já gravados. Valem as permissões atuais da rota e a mesma ordem de erros de RF-07.
  Critério de aceite: definir e depois trocar o destino retorna `200` com o novo destino, e as linhas de paradas, itens do carrinho, dias e atividades continuam iguais; com `null`, o destino não muda; com um UUID inexistente, retorna `404` com `Destination not found` e nenhum campo da viagem é alterado.

- RF-09: As respostas de `POST /trips`, `PATCH /trips/{id}`, `GET /trips/{id}` e cada item de `GET /trips` ganham o campo `destination`, com `id`, `name`, `municipality`, `region` e `countryCode`, ou `null` se a viagem não tiver destino. Os campos atuais não mudam.
  Critério de aceite: uma viagem com destino o traz nas quatro respostas; uma viagem sem destino traz `destination: null` nas quatro.

- RF-10: Um usuário novo chega ao Feed Explorar usando somente a API.
  Critério de aceite: em um banco sem destinos, buscar, escolher um destino, criar uma viagem com ele e consultar `GET /trips/{id}/explore` retorna `200`, e a busca de atrações usa as coordenadas do destino escolhido.

- RF-11: Um local novo, adicionado ao carrinho de uma viagem com destino definido pela API, fica ligado a esse destino. O código já faz isso; a entrega precisa comprovar.
  Critério de aceite: após o fluxo de RF-10, adicionar ao carrinho um local que não está no catálogo grava `places.destination_id` com o destino da viagem.

- RF-12: `POST /destinations` com `externalId` ausente, `null`, vazio ou só com espaços cadastra um destino manual, com os dados enviados no corpo, sem consultar o provedor. `source` é ignorado, o registro é gravado com `source` igual a `MANUAL` e sem `external_id`. O registro guarda o usuário que o criou. `name` (não vazio), `countryCode` (existente em `countries`), `latitude` e `longitude` (dentro dos limites geográficos) são obrigatórios; `municipality` e `region` são opcionais. `name`, `municipality` e `region` têm os espaços das pontas removidos e, depois disso, no máximo 120 caracteres; `name` só com espaços é inválido, e `municipality` e `region` vazios são gravados como nulos. `countryCode` é aceito em minúsculas. Coordenadas com mais de 6 casas decimais são arredondadas. Retorna `200` com os mesmos campos de RF-05. Cada chamada cria um registro: duplicatas de destinos manuais não são evitadas. A restrição a quem o criou vale para a busca; o uso do `id` em viagens e paradas segue as regras comuns.
  Critério de aceite: um corpo válido cria uma linha com `source` `MANUAL` e `external_id` nulo, inclusive com o provedor indisponível; a ausência ou invalidez de um campo obrigatório, inclusive das coordenadas, ou um texto com 121 caracteres retorna `400` com `Invalid request body`, sem gravar; textos com 120 caracteres são aceitos; `" Gramado "` é gravado como `Gramado`, `br` como `BR` e `-29.37861049` como `-29.378610`; duas chamadas iguais criam dois registros; o destino manual pode ser usado em uma viagem e aparece na busca de quem o criou.

- RF-13: O banco passa a ter a tabela `countries`, com o código de duas letras (chave, como `BR` e `US`), o código de três letras (como `BRA` e `USA`) e o nome em inglês (como `Brazil` e `United States`). Ela já vem preenchida com 250 registros: os 249 da ISO 3166-1 e Kosovo (`XK`, `XKX`), usado pelo GeoNames. Os nomes são os de uso comum em inglês, como `Bolivia`, e não os oficiais da ISO. `destinations.country_code` passa a referenciar essa tabela. O nome do país nas respostas vem sempre dela, e não do texto enviado pelo provedor.
  Critério de aceite: com o provedor simulado devolvendo o código `US` e o nome `EUA`, a opção traz `countryCode` `US` e `country` `United States`; o banco recusa um destino com código ausente de `countries`; há 250 registros, e códigos e nomes não se repetem.

## Requisitos não funcionais
- RNF-01: Acesso. `GET /destinations` e `POST /destinations` exigem perfil ativo. A ordem das verificações é: token, corpo JSON ilegível, perfil e, por último, a validade dos parâmetros e campos. Corpo ausente e campo com tipo incompatível, como `"latitude": "abc"`, contam como corpo ilegível, mesmo que o campo fosse ignorado.
  Critério de aceite: nas duas rotas, sem token retorna `401`; sem cadastro, `404` com `User profile not found`; suspenso, `403` com `User is suspended`; nesses casos, o provedor não é consultado; um usuário sem cadastro que envia `query` com 2 caracteres recebe `404`, não `400`; o mesmo usuário que envia `"latitude": "abc"` recebe `400`.

- RNF-02: Concorrência. Escolhas simultâneas do mesmo destino do provedor criam um único registro.
  Critério de aceite: em teste com PostgreSQL, duas chamadas simultâneas de `POST /destinations` para o mesmo destino não salvo retornam `200` com o mesmo `id`, e existe uma única linha.

- RNF-03: Transações. O provedor não é consultado durante uma transação do banco.
  Critério de aceite: um teste verifica que não há transação ativa no momento da consulta ao provedor, na busca e na escolha.

- RNF-04: Conexão. O backend reutiliza um único cliente HTTP em todas as consultas ao provedor, com tempo limite configurável e padrão de 5 segundos para a chamada inteira. Não há nova tentativa automática.
  Critério de aceite: a revisão do código confirma um único cliente HTTP, criado na inicialização; um teste com o provedor simulado demorando mais que o limite resulta em provedor indisponível.

- RNF-05: Consultas. Listar viagens não faz uma consulta adicional ao banco por viagem para obter o destino.
  Critério de aceite: em teste, listar 1 ou 10 viagens com destinos diferentes executa a mesma quantidade de consultas.

- RNF-06: Banco de dados. As mudanças de esquema ficam em uma nova migration, V5: criar e preencher `countries`, ligar `destinations.country_code` a ela, permitir `destinations.external_id` nulo e guardar em `destinations` o usuário que criou cada destino manual. Se esse usuário for excluído, o destino permanece, sem criador, e deixa de aparecer em buscas. As migrations V1 a V4 não são alteradas.
  Critério de aceite: em teste com PostgreSQL, a V5 é aplicada em um banco vazio e em um banco na V4 com os dados de demonstração, sem perder registros; excluir o criador de um destino manual mantém o destino e as viagens de outros usuários que o utilizem; nenhum arquivo de migration existente é modificado.

- RNF-07: Testes. Há testes automatizados para os critérios de RF-01 a RF-13, RNF-01, RNF-02, RNF-03, RNF-05 e RNF-06 e para o tempo limite de RNF-04. Nenhum teste acessa o provedor real.
  Critério de aceite: com Java 17, `./mvnw test` e `./mvnw -Pdatabase-it verify`, executados em `trip.share/`, terminam sem falhas.

- RNF-08: Documentação. O contrato documentado corresponde ao comportamento entregue.
  Critério de aceite: `docs/openapi.yaml`, as páginas das rotas de viagem em `docs/api/trips/` e duas páginas novas, uma por rota de destinos, descrevem entradas, respostas e erros; o índice `docs/api/README.md` passa de 22 para 24 operações; em `docs/especificacao-do-projeto.md`, o RF-04 de produto aparece como "Implementado" no quadro-resumo e no bloco de situação, a matriz de rastreabilidade inclui as rotas e os testes novos, e a questão Q-01 (relação entre o destino da viagem e as paradas) aparece como resolvida, com a decisão de não criar parada; `docs/database.md` e `docs/database-dictionary.md` descrevem a V5, a tabela `countries` e os destinos manuais.

## Fora de escopo
- Alterar o frontend: campo de busca, espera entre teclas, cancelamento de buscas, seletor de país, botão "buscar mais opções" e atribuição do provedor.
- Remover o destino de uma viagem. O contrato só permite defini-lo ou trocá-lo.
- Carregar cidades previamente no banco.
- Atualizar, expirar, editar ou apagar destinos já salvos, inclusive os manuais.
- Ligar o país dos locais (`places.country_code`) à tabela `countries`.
- Criar rota para listar países.
- Separar bairros que o provedor classifica como povoado (`PPL`), como Tambaú, em João Pessoa.
- Alterar as rotas de paradas e as regras do Feed Explorar.
- Preferências de viagem.

## Questões em aberto
Nenhuma.

## Histórico
- v1: versão inicial
- v2: respostas do usuário às perguntas da revisão da v1. As sugestões para QA-01 a QA-11 foram aceitas, exceto onde as respostas abaixo dizem outra coisa.
  - Fluxo: a busca usa primeiro o banco, com `more=true` para buscar mais opções no provedor; as opções trazem `id` quando já salvas, para não salvar de novo (Contexto, RF-01, RF-04). A reserva para quando o provedor está fora do ar deixa de existir, porque o banco já é consultado primeiro.
  - Q1: HTTP 400 do provedor na consulta por identificador significa "não encontrado" (Contexto, RF-05).
  - Q2, Q3, Q4 e Q5: tipos aceitos de município para cima, sem bairros; 10 resultados pedidos; origem de `municipality` e `region` (RF-02).
  - Q6: nome do país normalizado em inglês pela tabela `countries` (RF-13, novo).
  - Q7 e Q11: busca no banco em qualquer `source` e ordenação (RF-04).
  - Q8: `externalId` vazio cadastra um destino manual (RF-12, novo).
  - Q9 e Q10: perfil verificado antes dos parâmetros; `country` vazio equivale a não informado (RNF-01, RF-01).
  - Q12 e Q15: uma única consulta em buscas simultâneas; listas vazias não são guardadas e entradas vencidas não são usadas (RF-03).
  - Q13: 5 segundos para a chamada inteira (RNF-04).
  - Q6 e Q8 exigem mudar o banco: RNF-06 passa a permitir a migration V5.
- v3: respostas do usuário às questões QA-12 a QA-14.
  - QA-12: as coordenadas do destino manual continuam obrigatórias, e o frontend pede que o usuário as digite (Contexto, RF-12).
  - QA-13: um destino manual não aparece na busca de outros usuários, somente na de quem o criou; para isso, o banco passa a guardar o criador (Contexto, RF-04, RF-12, RNF-06).
  - QA-14: limite de 120 caracteres para nome, município e região, o mesmo usado nos nomes de viagens e paradas (RF-12).
- v4: sugestões para as perguntas Q1 a Q11 da revisão da v3, aceitas pelo usuário.
  - Q1: busca atendida pela memória retorna `200` com o provedor indisponível; corrige uma contradição (RF-04).
  - Q2 e Q8: país enviado ao provedor como filtro e valores aceitos em `country` e `more` (RF-01).
  - Q3: país ausente de `countries` retorna `404` ao salvar (RF-05).
  - Q4, Q5 e Q6: limpeza dos textos, país em minúsculas e arredondamento das coordenadas (RF-12).
  - Q7: origem dos nomes e quantidade de países (RF-13).
  - Q9 e Q11: resultado das buscas simultâneas e ordenação do banco (RF-03, RF-04).
  - Q10: campo com tipo incompatível conta como corpo ilegível (RNF-01).
- v4 aprovada pelo usuário em 12 de dezembro de 2026, com as sugestões acima, sem nova revisão.
