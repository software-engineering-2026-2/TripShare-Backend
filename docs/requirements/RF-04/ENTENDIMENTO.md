# Entendimento da SPEC — RF-04: destino da viagem (versão lida: v3)

## 1. Objetivo em uma frase
Permitir que o usuário busque uma localidade pelo nome, salve a escolhida (do provedor ou digitada manualmente) e a use como destino da viagem, para que um usuário novo consiga chegar ao Feed Explorar.

## 2. Requisitos como entendi
| ID | O que entendi (com minhas palavras) | Como eu testaria |
|----|-------------------------------------|------------------|
| RF-01 | `GET /destinations` recebe `query` (3 a 100 caracteres sem os espaços das pontas), `country` e `more` opcionais, e devolve `200` com até 10 opções ou `[]`. Parâmetro inválido dá `400` `Invalid search parameters`. | Chamadas com `query` ausente, com 2, 3, 100 e 101 caracteres e só com espaços; `country` `br`, `BR`, vazio, `ZZ` e `BRA`; conferir todos os campos da opção e que o provedor simulado não é chamado nos `400`. |
| RF-02 | Filtrar a resposta do provedor pelos tipos `PPL*` (menos `PPLX`), `ISL`, `ISLS`, `ADM1`, `ADM2` e `PCL*`; descartar opções sem país, sem coordenadas ou com país fora de `countries`; pedir 10 resultados e manter a ordem. | Provedor simulado com a lista do critério; conferir itens, ordem e limite enviado. |
| RF-03 | Guardar em memória, por 6 horas, a lista já filtrada de cada par texto e país; até 1.000 entradas; não guardar vazios nem erros; buscas iguais simultâneas geram uma consulta. | Relógio controlável e contador de chamadas no provedor simulado; 10 threads iguais; 1.001 buscas distintas. |
| RF-04 | `more=false`: busca por prefixo no banco (manuais só do próprio usuário) e, se nada for achado, memória e depois provedor. `more=true`: direto para memória e provedor. Preencher `id` conforme o estado do banco na hora da resposta. `503` se o provedor for necessário e falhar. | Cenários do critério com Gramado salva, dois usuários, provedor fora do ar e opção salva depois de entrar na memória; nomes com `%` e `_`. |
| RF-05 | `POST /destinations` com `externalId` grava os dados obtidos do provedor pelo identificador, ignorando os demais campos do corpo. | Corpo com nome e coordenadas falsos; `source` e `externalId` inválidos dão `400` sem consulta; identificador inexistente, tipo não aceito ou dados faltantes dão `404`; contar linhas. |
| RF-06 | Destino do provedor já salvo é devolvido sem consulta e sem alteração; não salvo com provedor fora do ar dá `503`. | Repetir a chamada com o provedor simulado desligado; comparar `id`, linha e número de consultas. |
| RF-07 | `POST /trips` aceita `destinationId` opcional; inexistente dá `404`; erro de período vem antes; não cria parada. | Criar com destino válido, inexistente, `null`, ausente e com período inválido; contar viagens e paradas. |
| RF-08 | `PATCH /trips/{id}` define ou troca o destino; ausente ou `null` preserva; nada mais é alterado. | Comparar linhas de paradas, carrinho, dias e atividades antes e depois; UUID inexistente junto com outro campo não altera nada. |
| RF-09 | As quatro respostas de viagem ganham `destination` (objeto de cinco campos ou `null`). | Conferir o JSON das quatro rotas, com e sem destino. |
| RF-10 | Fluxo completo só pela API, partindo de banco sem destinos, até o Feed Explorar retornar `200`. | Teste de ponta a ponta com provedores simulados, verificando as coordenadas usadas na busca de atrações. |
| RF-11 | Comprovar que um local novo no carrinho recebe o destino da viagem. | Continuar o fluxo de RF-10 e ler `places.destination_id`. |
| RF-12 | `POST /destinations` sem `externalId` cria um destino `MANUAL` com os dados do corpo, registra o criador, valida os campos e não evita duplicatas. | Corpo válido, cada obrigatório ausente ou inválido, textos de 120 e 121 caracteres, chamada repetida, provedor fora do ar, uso em viagem. |
| RF-13 | Criar e preencher `countries` (ISO 3166-1 e Kosovo), referenciada por `destinations.country_code`; o nome do país sai sempre dela. | Provedor simulado com `US` e `EUA`; inserir destino com código inexistente; conferir unicidade. Não sei testar se a lista e os nomes estão corretos (ver A7). |
| RNF-01 | As duas rotas exigem perfil ativo; ordem: token, JSON ilegível, perfil, validade dos campos. | Combinar erros, por exemplo usuário sem cadastro com `query` curta, e conferir qual vence. |
| RNF-02 | Escolhas simultâneas do mesmo destino do provedor criam uma linha, e todas recebem o mesmo `id`. | Duas threads sincronizadas em PostgreSQL. |
| RNF-03 | Nenhuma transação aberta durante a consulta ao provedor. | O provedor simulado registra se há transação ativa, na busca e na escolha. |
| RNF-04 | Um único cliente HTTP, limite total configurável (padrão de 5 s), sem nova tentativa. | Provedor simulado lento com limite reduzido, resultando em `503`; revisão do código para o cliente único. |
| RNF-05 | Listar viagens não gera uma consulta por viagem para obter o destino. | Contar consultas SQL com 1 e 10 viagens de destinos diferentes. |
| RNF-06 | V5 cria `countries`, a chave estrangeira, `external_id` nulo e o criador; excluir o criador mantém o destino sem criador. | Aplicar em banco vazio e em banco V4 com demonstração; excluir o criador; verificar o diff das migrations. |
| RNF-07 | Testes automatizados para os critérios listados, sem acesso ao provedor real. | Rodar os dois comandos em `trip.share/`, com Java 17. |
| RNF-08 | Documentação atualizada nos arquivos citados. | Conferir a lista de arquivos e comparar o contrato com as respostas reais. |

## 3. Premissas que precisei assumir
- P1: `country` é enviado ao provedor como filtro, e os 10 resultados pedidos já são do país escolhido (afeta: RF-01, RF-02, RF-04). Se estiver errada: o backend filtra depois, e a lista pode ficar vazia mesmo havendo cidades daquele país.
- P2: `country` inexistente em `countries` devolve `[]` sem consultar o provedor, inclusive com ele fora do ar (afeta: RF-01, RF-04). Se estiver errada: `country=ZZ` pode retornar `503`.
- P3: as 6 horas contam a partir da gravação na memória, e não do último uso (afeta: RF-03). Se estiver errada: muda a política de expiração.
- P4: `more` não faz parte da chave da memória; uma busca com `more=false` aproveita a entrada criada com `more=true`, e vice-versa (afeta: RF-03, RF-04). Se estiver errada: há o dobro de entradas e de consultas.
- P5: nas opções do provedor ou da memória que já estão salvas, só o `id` vem do banco; os demais campos continuam sendo os do provedor (afeta: RF-04). Se estiver errada: os campos exibidos precisam vir do registro salvo.
- P6: o criador só é gravado em destinos manuais; nos do provedor fica nulo (afeta: RF-05, RNF-06). Se estiver errada: a escolha de um destino do provedor também registra o usuário.
- P7: os limites geográficos são inclusivos, latitude de -90 a 90 e longitude de -180 a 180 (afeta: RF-12). Se estiver errada: mudam as validações nos extremos.
- P8: no PATCH, existência da viagem e permissão são verificadas antes do período, e o destino por último (afeta: RF-08). Se estiver errada: um usuário sem permissão poderia receber `404` de destino em vez do erro de acesso.
- P9: todos os destinos existentes em um banco V4 têm `country_code` presente em `countries` (afeta: RNF-06, RF-13). Se estiver errada: a V5 falha ao criar a referência e precisa tratar essas linhas.

## 4. Ambiguidades e contradições
- A1: RF-04 — contradição entre regra e critério. A regra só dá `503` quando o provedor é necessário; o critério diz que, com o provedor indisponível, a busca atendida pelo banco retorna `200` "e as outras, `503`". Leitura 1: uma busca atendida pela memória retorna `200`. Leitura 2: só o banco retorna `200`, e a busca que está na memória dá `503`.
- A2: RF-01, RF-02, RF-04 — "respeitando `country`" só aparece na busca no banco. Leitura 1: o país é enviado ao provedor. Leitura 2: o backend pede 10 resultados mundiais e filtra depois. Os resultados são diferentes, e nenhum critério distingue as duas.
- A3: RF-02, RF-05 — a busca descarta localidades cujo país não está em `countries`, mas o `404` de RF-05 cita só identificador inexistente, tipo não aceito ou "sem os dados obrigatórios". Leitura 1: país fora da tabela também dá `404`. Leitura 2: o caso não está previsto, e a gravação falha no banco com erro interno.
- A4: RF-12 — tratamento dos textos do destino manual. Leitura 1: remover os espaços das pontas, recusar `name` só com espaços, medir os 120 caracteres depois disso e gravar `municipality` e `region` vazios como nulos. Leitura 2: gravar como veio, aceitando `"   "` como não vazio. Isso afeta a busca por prefixo (` Gramado` não seria achado por `gram`) e a ordenação com nulos no fim.
- A5: RF-12, RF-01 — `countryCode` em minúsculas no cadastro manual. Leitura 1: `br` é normalizado para `BR`, como na busca. Leitura 2: `br` não existe em `countries` e retorna `400`.
- A6: RF-12 — coordenadas com mais de 6 casas decimais. Leitura 1: arredondar ao gravar. Leitura 2: retornar `400`.
- A7: RF-13 — "nome em inglês" não indica a fonte. Leitura 1: nomes curtos comuns (`United States`, `Bolivia`, `Turkey`). Leitura 2: nomes da ISO (`United States of America (the)`, `Bolivia (Plurinational State of)`, `Türkiye`). O exemplo `United States` só resolve um caso, e o critério não verifica a quantidade nem a completude dos países.
- A8: RF-01 — `country` com dois caracteres que não são letras (`12`, `B1`). Leitura 1: `400`, por não ser "código de duas letras". Leitura 2: `200` com `[]`, porque o critério só recusa tamanho diferente de 0 e 2 e o código não existe em `countries`.
- A9: RF-01 — valores de `more`. Leitura 1: só `true` e `false` exatos são válidos, e `more=`, `more=TRUE` e `more=1` dão `400`. Leitura 2: `more=` equivale a não informado, como em `country`, e variações comuns são aceitas.
- A10: RF-03 — buscas simultâneas iguais quando a consulta única falha ou vem vazia. Leitura 1: todas recebem o mesmo `503` ou `[]`. Leitura 2: como erros e vazios não são guardados, cada busca em espera consulta o provedor de novo. O critério das 10 buscas não diz qual é o resultado da consulta.
- A11: RNF-01, RF-05, RF-12 — campo com tipo errado em um corpo JSON bem formado, por exemplo `"latitude": "abc"`. Leitura 1: conta como JSON ilegível, e um usuário sem cadastro recebe `400`; com `externalId` válido, também dá `400`. Leitura 2: é invalidez de campo, verificada depois do perfil (`404`), e com `externalId` válido o campo é ignorado e a chamada retorna `200`.
- A12: RF-04 — ordenação "por nome, região e município". Leitura 1: ordem sem distinguir maiúsculas, independente do ambiente. Leitura 2: ordem da collation padrão do banco, que varia entre ambientes para maiúsculas e acentos. O teste pode passar em um banco e falhar em outro.

## 5. Fora de escopo (como entendi)
- Qualquer mudança no frontend, inclusive a exibição da atribuição do provedor.
- Remover o destino de uma viagem; só é possível definir ou trocar.
- Carga prévia de cidades e atualização, expiração, edição ou exclusão de destinos salvos.
- Ligar `places.country_code` a `countries` e criar rota de listagem de países.
- Separar bairros classificados como `PPL`.
- Alterar rotas de paradas e regras do Feed Explorar.
- Preferências de viagem.

## 6. Perguntas para o autor
- Q1 (A1): com o provedor fora do ar, uma busca que está na memória retorna `200`? O critério de RF-04 pode ser corrigido para dizer isso?
- Q2 (A2, P1, P2): `country` é enviado ao provedor como filtro? E `country` inexistente devolve `[]` sem consultar o provedor?
- Q3 (A3): escolher uma localidade cujo país não está em `countries` retorna `404` com `Destination not found`?
- Q4 (A4): no destino manual, os espaços das pontas são removidos, `name` só com espaços é recusado e `municipality` e `region` vazios viram nulos? O limite de 120 é medido antes ou depois?
- Q5 (A5): `countryCode` em minúsculas é aceito no destino manual?
- Q6 (A6): coordenadas com mais de 6 casas decimais são arredondadas ou recusadas?
- Q7 (A7): qual é a fonte dos nomes em inglês e quantos registros `countries` deve ter?
- Q8 (A8, A9): `country=12`, `more=`, `more=TRUE` e `more=1` retornam `400`?
- Q9 (A10): quando a consulta compartilhada falha ou vem vazia, todas as buscas simultâneas recebem esse mesmo resultado?
- Q10 (A11): um campo com tipo errado conta como JSON ilegível, verificado antes do perfil, mesmo quando seria ignorado por haver `externalId`?
- Q11 (A12): a ordenação deve ignorar maiúsculas e ser igual em qualquer ambiente, ou vale a collation do banco?

## 7. Veredito
PRECISA DE AJUSTE — o critério de RF-04 contradiz a regra do `503`, e faltam definições que mudam o comportamento, como o filtro de país no provedor, o `404` de RF-05 e a normalização do destino manual.
