# TripShare — Contexto, requisitos funcionais e situação da implementação

**Estado:** requisitos funcionais oficiais `RF-01`–`RF-16` (versão final do documento de requisitos da equipe, após a revisão de escopo de 17 de novembro de 2026), com a situação de cada um no backend.

**Data desta versão:** 9 de dezembro de 2026.

## 1. Como utilizar este documento

Este documento explica o que é o TripShare, para que serve cada funcionalidade e o que o backend já implementa. É a referência de produto para a equipe e para agentes.

- Antes de alterar uma funcionalidade, leia o RF correspondente (seção 8) e o bloco **Situação no backend**.
- O texto de cada RF descreve o comportamento **esperado do produto** (frontend e backend). O bloco de situação descreve o **que existe no código** deste repositório.
- Para detalhes de uma rota, siga o link para [`docs/api/`](api/README.md). O contrato estruturado está em [`openapi.yaml`](openapi.yaml).
- Questões em aberto e divergências (seção 12) não são regras aprovadas. Não as resolva por conta própria: registre e pergunte.
- Se o código divergir deste documento, registre a diferença e identifique se é uma falha de implementação ou uma mudança de especificação.

## 2. Contexto e objetivo

O TripShare é uma plataforma de planejamento de viagens. O viajante cadastra uma viagem, descobre locais do destino em um feed, junta as atrações que quer visitar em um carrinho e transforma esse carrinho em um roteiro por dia, gerado automaticamente ou montado à mão, visualizado em timeline e em mapa.

O planejamento costuma exigir consultas a redes sociais, aplicativos de mapas e sites de avaliação. Essa descentralização deixa o processo demorado e dificulta reunir as informações. Além disso, roteiros prontos nem sempre correspondem às preferências e à duração da viagem, e roteiros de agências podem ter custo adicional.

A solução centraliza a descoberta de locais, a organização das atrações e a geração de roteiros personalizáveis em um só lugar.

## 3. Problemas identificados

### P-001 — Descentralização das informações

| Aspecto | Descrição |
| --- | --- |
| Problema | As informações para montar um roteiro estão distribuídas entre redes sociais, aplicativos de mapas e sites de avaliação. |
| Pessoas afetadas | Viajantes que pesquisam atrações, restaurantes e pontos turísticos. |
| Impacto | Mais tempo e esforço de planejamento. |
| Resposta nos RFs | Feed Explorar e detalhes de locais (RF-06, RF-07), carrinho (RF-08, RF-09), roteiro em timeline e mapa (RF-14, RF-15). |

### P-002 — Roteiros pouco adequados às preferências individuais

| Aspecto | Descrição |
| --- | --- |
| Problema | Roteiros disponíveis nem sempre correspondem às preferências, aos interesses e à duração da viagem. |
| Pessoas afetadas | Viajantes que querem atividades adequadas aos seus interesses e ao tempo disponível. |
| Impacto | Necessidade de adaptar roteiros existentes ou criar itinerários do zero. |
| Resposta nos RFs | Restrições de horário (RF-10), geração inteligente (RF-11), montagem e edição manual (RF-12, RF-13), preferências de viagem (RF-16). |

### P-003 — Compartilhamento de experiências (fora do escopo atual)

Publicar, compartilhar, avaliar e favoritar roteiros fazia parte da proposta inicial, mas foi retirado na revisão de escopo de 17/11. Não há RF vigente para isso. Veja a seção 5.

## 4. Atores

| Ator | Descrição |
| --- | --- |
| Visitante | Pessoa não autenticada. Pode se cadastrar (RF-01) e entrar (RF-02). |
| Usuário autenticado | Possui sessão válida (token Firebase) e perfil cadastrado no TripShare. |
| Proprietário | Usuário autenticado dono da viagem. É o único que pode editar, excluir e planejar a viagem e seus roteiros. |
| Usuário com acesso ao roteiro | Quem pode visualizar o roteiro (RF-14, RF-15). Hoje equivale ao proprietário, pois as viagens são privadas. |
| Firebase Authentication | Serviço externo que gerencia credenciais (Google ou e-mail e senha), tokens e redefinição de senha. |
| Serviço de locais | Fonte externa do catálogo de locais. O backend tem um cliente para o Foursquare Places. |
| Serviços de rotas e mapas | Fontes externas para deslocamentos (RF-11) e exibição em mapa (RF-15). Ainda não definidos no backend. |

## 5. Escopo

**No escopo (RF-01–RF-16):** cadastro, autenticação e perfil; cadastro, edição e exclusão de viagens privadas; Feed Explorar e detalhes de locais; carrinho global e do dia; restrições de horário; geração inteligente e montagem manual de roteiros; gestão das atividades; visualização em timeline e mapa; preferências de viagem.

**Fora do escopo atual** (retirados na revisão de 17/11; não implementar sem nova decisão): publicação e visibilidade pública de roteiros, compartilhamento, avaliações, comentários e interações, favoritos, ranking de roteiros, seguidores, moderação, reservas, pagamentos, mensagens e edição colaborativa.

## 6. Conceitos do domínio

| Termo | Definição | Representação no backend |
| --- | --- | --- |
| Viagem | Planejamento privado de um usuário, com título, destino e período (datas de início e término). A duração em dias inclui as duas datas. | Tabela `trips` (`name`, `origin`, `start_date`, `end_date`, `destination_id` opcional). |
| Destino | Onde a viagem ou a parada acontece, em geral uma cidade. É escolhido antes dos locais. | Tabela `destinations` (`source`, `external_id`, nome, município, região, país e coordenadas) e `countries`. [Busca](api/destinations/search-destinations.md) e [cadastro](api/destinations/create-destination.md) em `/destinations`. |
| Itinerário / parada | Trecho da viagem em um destino (ex.: "Lisboa"), com período próprio dentro da viagem. | Tabela `itineraries`, ligada opcionalmente a um destino (`destination_id`). CRUD em `/trips/{id}/itineraries`. |
| Dia | Data da viagem. Cada dia possui um roteiro, criado vazio com a viagem. | Tabela `itinerary_days` (um registro por data da viagem). Consultas e edição em [roteiros diários](api/README.md). |
| Roteiro do dia | Sequência de atividades de um dia, com horário de início e duração, entre o horário de saída (padrão 08:00) e o de retorno (padrão 20:00). | Atividades de um `itinerary_days`, que guarda `departure_time` e `return_time` (padrão 08:00/20:00). [API do dia](api/days/get-day.md). |
| Atividade | Item do roteiro: um local do catálogo ou uma atividade manual (nome e, opcionalmente, localização), com horário, duração e observações. | Tabela `activities` (`starts_at` e `duration_minutes` obrigatórios, término calculado, `description` = observações, coordenadas, `place_id` opcional). Gerenciada junto com o roteiro diário. |
| Local | Ponto de interesse (atração, museu, restaurante etc.), com nome, categoria, descrição, localização e, quando houver, endereço, horários, duração estimada e custos. | Tabela `places` (`source`, `external_id`, destino opcional, categoria, interesse, bairro, foto, duração estimada, nível de preço), `place_opening_hours` e cliente Foursquare. |
| Feed Explorar | Feed de cards de locais do destino, filtrável por categoria e pelos interesses da viagem. | [API do Feed Explorar](api/trips/explore-trip.md). |
| Carrinho | Lista de atrações escolhidas para a viagem. **Carrinho global:** itens sem dia. **Carrinho do dia:** itens com dia, mas sem horário. | Tabela `cart_items` (`itinerary_day_id` nulo = global). [API de inclusão](api/trips/add-cart-item.md). |
| Itens não alocados | Itens do carrinho (global ou do dia) que ainda não estão no roteiro com horário. | Linhas de `cart_items`; ao receber horário, o item vira `activities`. [Listagem](api/trips/list-cart-items.md), [edição](api/trips/update-cart-item.md) e [remoção](api/trips/delete-cart-item.md). |
| Restrição de horário | Regra de um item do carrinho: **livre**, **início fixo** ou **janela de visita** entre dois horários, além do dia preferencial. | Colunas `time_constraint`, `constraint_start`, `constraint_end` em `cart_items` e `activities`; o dia preferencial é `cart_items.itinerary_day_id`. [API de restrição](api/trips/update-cart-item-time-constraint.md). |
| Roteiro inteligente | Roteiro gerado automaticamente por proximidade, respeitando restrições e horários de saída e retorno. | Não implementado. |
| Roteiro manual | Roteiro montado pelo usuário, que define o horário e a ordem de cada atração. | Não implementado. |
| Turno | Agrupamento visual por horário: Manhã, Tarde, Noite e Madrugada. | Responsabilidade do frontend. |
| Preferências de viagem | Interesses opcionais da viagem: praias, trilhas, restaurantes, cafés, museus, pontos turísticos e vinícolas. | Tabela de referência `interests` e junção `trip_interests`. Sem API. |

## 7. Quadro-resumo

Situação no backend: **Implementado** (comportamento principal atendido), **Parcial** (atendido em parte; ver lacunas), **Não implementado** (sem rota; pode haver tabela ou infraestrutura preparada).

| Código | Nome | Prioridade | Situação no backend |
| --- | --- | --- | --- |
| RF-01 | Cadastrar usuário | Essencial | Implementado |
| RF-02 | Autenticar usuário e encerrar sessão | Essencial | Implementado |
| RF-03 | Visualizar e editar perfil do usuário | Importante | Implementado |
| RF-04 | Cadastrar e consultar viagens | Essencial | Implementado |
| RF-05 | Editar ou excluir viagem | Essencial | Implementado |
| RF-06 | Consultar detalhes de locais e atividades | Essencial | Parcial |
| RF-07 | Visualizar Feed Explorar | Essencial | Implementado |
| RF-08 | Adicionar atração ao carrinho | Essencial | Implementado |
| RF-09 | Gerenciar itens não alocados | Essencial | Implementado |
| RF-10 | Definir restrições de horário | Importante | Implementado |
| RF-11 | Gerar roteiro inteligente (viagem ou dia) | Essencial | Não implementado |
| RF-12 | Gerar roteiro manualmente | Essencial | Implementado |
| RF-13 | Gerenciar e salvar atividades do roteiro | Essencial | Implementado |
| RF-14 | Visualizar roteiro em timeline e alternar modos de visualização | Essencial | Parcial |
| RF-15 | Visualizar roteiro no mapa | Essencial | Não implementado |
| RF-16 | Definir preferências de viagem | Desejável | Não implementado |

A migration `V2` já criou o armazenamento de RF-01 (aceite de termos), RF-04 (destino), RF-06/RF-07 (detalhes e horários de locais, interesses) e RF-08–RF-13 e RF-16 (carrinho, restrições, janela diária, duração e estimativas das atividades, preferências). A situação acima mede **rotas**: com tabela pronta e sem API, o RF continua "Não implementado". Detalhes em [database.md](database.md).

## 8. Requisitos funcionais

Os identificadores são estáveis; use-os em tarefas, testes, PRs e commits. Os códigos `RNF/...` remetem ao documento de requisitos da equipe (seção 11).

### RF-01 — Cadastrar usuário

**Para que serve:** criar a conta do viajante no TripShare, ligada à identidade do Firebase.

- **Descrição:** cadastro por dois métodos, ambos gerenciados pelo Firebase Authentication: conta Google ou e-mail e senha. Em ambos são solicitados apenas os dados mínimos: nome de exibição e nome de usuário (único). O e-mail identifica uma única conta, independentemente do método.
- **Atores:** Visitante. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-02, RNF/SEG-04, RNF/SEG-06, RNF/PER-01, RNF/LEG-01, RNF/LEG-04, RNF/LEG-06, RNF/LEG-07, RNF/LEG-12, RNF/LEG-15.
- **Pré-condições:** formulário de cadastro acessível; usuário ainda não autenticado.
- **Pós-condições:** conta criada, vinculada ao identificador do Firebase e disponível para autenticação; aceite dos termos registrado com data e versão; a senha, quando houver, é armazenada apenas pelo Firebase e nunca exibida.
- **Fluxo principal:**
  1. O visitante escolhe "Continuar com Google" ou "Cadastrar com e-mail e senha".
  2. No Google, autentica-se no provedor; no e-mail e senha, informa e-mail, senha e confirmação, e o Firebase cria a credencial.
  3. O sistema solicita nome de exibição, nome de usuário e o aceite dos Termos de Uso e da Política de Privacidade.
  4. O sistema valida os dados, registra a conta e apresenta a confirmação.
- **Fluxos alternativos:**
  1. Passo 2 ou 4, dados inválidos (e-mail mal formatado, senha fraca, confirmação diferente, campo vazio ou acima do limite): informar os campos a corrigir, sem criar a conta.
  2. Passo 2, e-mail já cadastrado por qualquer método: informar que a conta existe e orientar o acesso pelo método original (RF-02), sem duplicar.
  3. Passo 4, nome de usuário em uso ou termos não aceitos: solicitar outro nome ou o aceite, sem criar a conta.

> **Situação no backend — Implementado**
> - Rota: [`POST /auth/register`](api/auth/register.md). O frontend cria a credencial no Firebase (passos 1–2) e envia o ID token. O backend cria `auth` (UID Firebase) e `users` com `username`, `name`, e-mail **lido do token**, mais `phone`, `bio` e `hometown` opcionais.
> - Atendido: unicidade de UID, e-mail e username (sem diferenciar maiúsculas) → `409`; validação de tamanho dos campos → `400`; senha nunca chega ao backend.
> - Aceite dos termos: o cadastro exige `termsOfUseVersion` e `privacyPolicyVersion` idênticas às versões configuradas no backend → `400` com `Current terms must be accepted` em caso de diferença. Grava um aceite por documento em `terms_acceptances`, com versão e data, na transação do perfil.
> - Decisão (Q-03): cada documento tem uma única versão, inicialmente `1.0`, fixa no frontend e configurada no backend. Contas criadas antes dessa regra não têm aceite registrado.
> - Divergência: o cadastro aceita `phone`, `bio` e `hometown`, além dos dados mínimos do RF.

### RF-02 — Autenticar usuário e encerrar sessão

**Para que serve:** permitir que o usuário entre e saia da conta e garantir que as funcionalidades de criação e interação exijam sessão válida.

- **Descrição:** entrar com conta Google ou com e-mail e senha, ambos pelo Firebase Authentication; recuperar a senha de contas criadas com e-mail; encerrar a sessão atual.
- **Atores:** Visitante e usuário autenticado. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-02, RNF/SEG-04, RNF/SEG-06, RNF/PER-01, RNF/LEG-01, RNF/LEG-07, RNF/LEG-10, RNF/LEG-15.
- **Pré-condições:** conta cadastrada para entrar (RF-01); sessão ativa para sair.
- **Pós-condições:** sessão iniciada após autenticação ou invalidada após o encerramento; e-mail de redefinição enviado quando solicitado.
- **Fluxo principal:**
  1. O visitante escolhe "Entrar com Google" ou informa e-mail e senha.
  2. O Firebase autentica as credenciais e o sistema verifica o cadastro da conta.
  3. O sistema inicia a sessão e apresenta a área do usuário.
  4. Ao selecionar Sair, a sessão atual é invalidada.
- **Fluxos alternativos:**
  1. Passo 2, e-mail ou senha incorretos: mensagem genérica de falha, sem indicar qual dado está errado.
  2. Passo 1 ou 2, login Google cancelado ou falha de comunicação: não iniciar sessão e permitir nova tentativa. Sessão expirada exige nova autenticação para ações protegidas.
  3. Passo 2, usuário autenticado no Firebase sem cadastro concluído no TripShare: redirecionar para a conclusão do cadastro (RF-01, passo 3).
  4. Passo 1, "Esqueci minha senha": o Firebase envia o link de redefinição, com a mesma mensagem de confirmação para e-mail cadastrado ou não. Contas só Google redefinem o acesso pelo Google.

> **Situação no backend — Implementado (o restante é responsabilidade do Firebase e do frontend)**
> - Rota: [`POST /auth/login`](api/auth/login.md). Verifica o token, confere o UID e devolve o perfil. Perfil inexistente → `404` (sinal para o fluxo alternativo 3); conta suspensa → `403`.
> - Sessão: o backend é **stateless**. Todas as rotas exigem `Authorization: Bearer <ID token>` em cada requisição ([autenticação](auth.md)). Token expirado → `401`.
> - Fora do backend: verificação de senha, mensagem genérica, redefinição de senha e logout (descartar o token no cliente / `signOut` do Firebase). Não há rota de logout nem revogação de token no backend.
> - Limitação: o `signOut` encerra a sessão no dispositivo, mas um ID token já emitido continua aceito pelo backend até expirar, em cerca de uma hora.

### RF-03 — Visualizar e editar perfil do usuário

**Para que serve:** permitir que o usuário mantenha seus dados de exibição sem expor o e-mail a terceiros.

- **Descrição:** visualizar o perfil e alterar nome de exibição, biografia e cidade de origem. O e-mail não aparece publicamente.
- **Atores:** Usuário autenticado. **Prioridade:** Importante.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-04, RNF/PER-01, RNF/LEG-01, RNF/LEG-05, RNF/LEG-06, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** usuário autenticado para editar o próprio perfil; perfil existente para consulta.
- **Pós-condições:** perfil atualizado; somente informações públicas exibidas a terceiros.
- **Fluxo principal:**
  1. O usuário abre a página de perfil e visualiza seus dados.
  2. O proprietário seleciona Editar e altera nome de exibição, biografia ou cidade de origem.
  3. O sistema valida e salva.
  4. O perfil é atualizado sem expor e-mail ou dados sensíveis.
- **Fluxos alternativos:**
  1. Passo 3, nome vazio ou campo acima do limite: rejeitar e indicar a correção.
  2. Passo 2, tentativa de editar perfil alheio: negar.

> **Situação no backend — Implementado**
> - Rotas: [`PATCH /users/me`](api/users/update-my-profile.md) (edita apenas o perfil do UID do token, então não há como editar perfil alheio) e [`GET /users/{id}`](api/users/get-public-profile.md) (devolve só `username`, `name`, `bio` e `hometown`, sem e-mail).
> - Limites: `name` não pode ficar em branco (≤120), `bio` ≤500, `hometown` ≤120.
> - Divergências: também edita `phone` (não previsto no RF). Não há `GET /users/me`: o perfil próprio completo é obtido pela resposta de `POST /auth/login` ou de `PATCH /users/me`.

### RF-04 — Cadastrar e consultar viagens

**Para que serve:** criar a viagem que serve de base para todo o planejamento (feed, carrinho e roteiros) e listar as viagens do usuário.

- **Descrição:** cadastrar uma viagem privada com título, destino e datas de início e término, calcular sua duração em dias e consultar as viagens da própria conta. A edição e a exclusão seguem o RF-05; as preferências opcionais, o RF-16.
- **Atores:** Usuário autenticado. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-04, RNF/PER-01, RNF/LEG-01, RNF/LEG-05, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** usuário autenticado; destino e período informados.
- **Pós-condições:** viagem privada registrada e vinculada ao usuário, pronta para receber roteiros.
- **Fluxo principal:**
  1. O usuário acessa Minhas viagens e seleciona Nova viagem.
  2. Informa título, destino e datas de início e término.
  3. O sistema identifica o destino e calcula os dias, incluindo as datas inicial e final.
  4. O sistema valida, registra a viagem e a apresenta na lista pessoal.
- **Fluxos alternativos:**
  1. Passo 3, destino ambíguo: apresentar opções de cidade, região e país.
  2. Passo 4, término anterior ao início ou destino não identificado: solicitar correção, sem salvar.

> **Situação no backend — Implementado**
> - Rotas: [`POST /trips`](api/trips/create-trip.md) recebe `name`, `origin` (opcional), `startDate`, `endDate` e `destinationId` (opcional), calcula `durationDays` (inclusivo) e recusa término anterior ao início (`400`); o dono é o usuário do token. [`GET /trips`](api/trips/list-trips.md) lista, paginadas, as viagens do usuário, e [`GET /trips/{id}`](api/trips/get-trip.md) consulta uma delas.
> - Paradas (destinos): [`/trips/{id}/itineraries`](api/README.md) cria, lista, consulta, edita e exclui itinerários manuais, com destino opcional (`destinationId`) e período dentro da viagem.
> - Destino: [`GET /destinations`](api/destinations/search-destinations.md) devolve opções com município, região e país (fluxo alternativo 1), primeiro dos destinos salvos e depois do Open-Meteo. [`POST /destinations`](api/destinations/create-destination.md) salva a escolha ou um destino manual. As respostas de viagem trazem `destination`.
> - Decisão (Q-01): o destino da viagem é opcional e **não** cria uma parada.
> - Limites: o provedor quase não devolve estados e classifica alguns bairros como povoado. O uso gratuito dele é restrito a fins não comerciais.
> - Divergência: a viagem tem `origin` (cidade de partida), que não aparece no RF. A criação grava um roteiro vazio por data da viagem (RF-12).

### RF-05 — Editar ou excluir viagem

**Para que serve:** permitir que o proprietário corrija a viagem ou a apague com segurança, sabendo o que será perdido.

- **Descrição:** o proprietário edita a viagem ou a exclui após confirmação. A exclusão remove os roteiros e os itens de carrinho vinculados, e a confirmação informa esse efeito.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-04, RNF/PER-01, RNF/LEG-01, RNF/LEG-02, RNF/LEG-05, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** viagem existente e pertencente ao usuário.
- **Pós-condições:** viagem atualizada ou excluída; na exclusão, roteiros e itens do carrinho deixam de existir. Viagens de outras contas continuam inacessíveis.
- **Fluxo principal:**
  1. O usuário abre uma viagem e escolhe Editar ou Excluir.
  2. Na edição, altera os dados e solicita salvar.
  3. O sistema valida o período e informa conflitos com dias já planejados antes de concluir.
  4. Na exclusão, informa os roteiros afetados e remove somente após confirmação.
- **Fluxos alternativos:**
  1. Passo 3, redução do período com atividades fora do intervalo: exigir realocação ou remoção antes de salvar.
  2. Passo 1, usuário não proprietário: negar. Passo 4, cancelamento: preservar a viagem e seus roteiros.

> **Situação no backend — Implementado**
> - Rotas: [`PATCH /trips/{id}`](api/trips/update-trip.md), [`GET /trips/{id}/delete-preview`](api/trips/preview-trip-deletion.md) e [`DELETE /trips/{id}?confirm=true`](api/trips/delete-trip.md). As paradas são editadas e excluídas (com `confirm=true`) por [`PATCH`/`DELETE /trips/{id}/itineraries/{itineraryId}`](api/README.md).
> - O PATCH preserva os dias mantidos por data, cria os novos e remove os dias retirados sem planejamento. Se o período excluir uma parada, retorna `409` com `conflicts`. Se excluir um dia com atividades, itens vinculados ou horários personalizados, retorna `409` com `dates`.
> - A prévia agrega dias, atividades e itens do carrinho da viagem e lista as paradas. A exclusão confirmada remove todo o planejamento da viagem em cascata. Excluir uma parada preserva o roteiro diário e o carrinho.

### RF-06 — Consultar detalhes de locais e atividades

**Para que serve:** dar ao usuário informação suficiente para decidir se adiciona um local ao roteiro, sem inventar dados.

- **Descrição:** ao selecionar um card do Feed Explorar ou um item da viagem, apresentar nome, categoria, descrição e localização. Endereço, coordenadas, horários de funcionamento, duração estimada da visita e custos aparecem quando disponíveis. Dados ausentes são identificados, com a origem das informações.
- **Atores:** Usuário autenticado; serviço de locais, quando utilizado. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/PER-01, RNF/PER-04, RNF/LEG-03, RNF/LEG-13, RNF/LEG-15, RNF/ECO-01.
- **Pré-condições:** local selecionado em um card do feed, no mapa ou em um roteiro acessível.
- **Pós-condições:** detalhes disponíveis exibidos, sem prometer horários, preços ou disponibilidade não confirmados.
- **Fluxo principal:**
  1. O usuário seleciona um local em uma área acessível.
  2. O sistema recupera os dados e identifica informações ausentes.
  3. O sistema apresenta os detalhes e a localização em mapa, quando disponível.
  4. O usuário pode voltar à lista ou adicionar o local ao carrinho (RF-08).
- **Fluxos alternativos:**
  1. Passo 2, local removido do catálogo: informar indisponibilidade. Atividades já salvas conservam nome e observações, sinalizando dados não verificados.
  2. Passo 3, sem descrição, coordenadas, horários ou custos: indicar "Não informado". Falha no mapa mantém os detalhes textuais.

> **Situação no backend — Parcial**
> - Rota: [`GET /trips/{id}/places`](api/trips/list-trip-places.md) lista, paginados, os locais do catálogo `places` usados pelas atividades de uma viagem do proprietário (nome, descrição, endereço, região, país, coordenadas; campos ausentes vêm `null`).
> - Infraestrutura sem rota: `ExternalPlaceClient` consulta o Foursquare Places (`places/{id}` e `places/search`) com cache em memória. O RF-07 usa a busca no feed. A API de detalhe continua pendente.
> - Banco (V2): `places` ganhou categoria, interesse, bairro, foto, duração estimada e nível de preço (nulo = "Não informado"); `place_opening_hours` guarda os horários por dia da semana.
> - Lacunas: não há rota de detalhe de um local, e `GET /trips/{id}/places` ainda não devolve esses campos, os horários nem a origem do dado (`source`, `external_id`, `source_url`). Excluir um local preserva nome e coordenadas das atividades (`place_id` passa a `NULL`).

### RF-07 — Visualizar Feed Explorar

**Para que serve:** ser a vitrine de descoberta do destino, de onde o usuário tira as atrações para o carrinho.

- **Descrição:** para o destino da viagem, apresentar um feed de cards de locais e atividades (atrações, museus e refeições) com foto, categoria, bairro e horário de funcionamento, filtrável por categoria e, quando houver, pelos interesses salvos na viagem (RF-16). Cada card permite consultar detalhes (RF-06) ou adicionar ao carrinho (RF-08).
- **Atores:** Usuário autenticado; serviço de locais, quando utilizado. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/PER-01, RNF/PER-04, RNF/LEG-03, RNF/LEG-13, RNF/LEG-15.
- **Pré-condições:** viagem cadastrada e selecionada; catálogo do destino acessível; preferências opcionais (RF-16).
- **Pós-condições:** cards do destino exibidos, indicando os locais já adicionados.
- **Fluxo principal:**
  1. O usuário acessa Explorar com uma viagem selecionada.
  2. O sistema consulta o catálogo do destino e aplica o filtro de categoria e os interesses da viagem, quando houver.
  3. Exibe os cards com foto, categoria, bairro e horário, indicando os já adicionados.
  4. O usuário consulta detalhes (RF-06) ou adiciona ao carrinho (RF-08).
- **Fluxos alternativos:**
  1. Passo 1, sem viagem selecionada: solicitar criar ou escolher uma (RF-04). Passo 3, nenhum local compatível com o filtro: oferecer limpar o filtro.
  2. Passo 2, fonte externa indisponível: usar dados disponíveis ou informar a falha; não inventar locais, horários ou preços.

> **Situação no backend — Implementado.** O [Feed Explorar](api/trips/explore-trip.md) consulta o Foursquare para o destino fixo ou uma parada da viagem, combina categoria com interesses salvos e indica locais presentes no carrinho ou no roteiro. O card expõe a referência externa para inclusão. A consulta individual continua no escopo do RF-06.
> - Fotos e horários não são solicitados ao Foursquare (campos Premium, cobrados por créditos). O card traz `placeType`, inferido pelas categorias, e o horário comercial padrão desse tipo, com `openingHoursEstimated: true`. `photoUrl` vem do catálogo ou é `null`, e o frontend exibe uma foto genérica por tipo. Detalhes na [página da rota](api/trips/explore-trip.md#tipo-do-estabelecimento-e-horários-estimados).

### RF-08 — Adicionar atração ao carrinho

**Para que serve:** guardar as atrações escolhidas, com ou sem dia e horário, antes de montar o roteiro.

- **Descrição:** adicionar um local ao carrinho da viagem, informando opcionalmente o dia e o horário de início e confirmando a duração estimada (sugerida pelo catálogo). Sem dia, o item vai para o carrinho global; com dia, para o carrinho do dia; com dia e horário, direto para o roteiro do dia.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/PER-01, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** viagem própria; local exibido no Feed Explorar ou na tela de detalhes.
- **Pós-condições:** item registrado no carrinho (global ou do dia) ou no roteiro do dia, com o contador atualizado e o local marcado como adicionado.
- **Fluxo principal:**
  1. O usuário seleciona adicionar em um local.
  2. Escolhe um dia ou "Qualquer dia", informa o horário (opcional) e confirma a duração.
  3. O sistema valida o dia e a duração.
  4. Registra o item e atualiza o contador.
- **Fluxos alternativos:**
  1. Passo 3, duração inválida ou dia fora da viagem: solicitar correção, sem adicionar.
  2. Passo 4, local já adicionado à viagem: sinalizar e não duplicar sem confirmação.

> **Situação no backend — Implementado.** A [inclusão de atração](api/trips/add-cart-item.md) aceita um local do catálogo ou do feed e grava no carrinho global, no carrinho do dia ou diretamente no roteiro. Retorna o total de itens não alocados e exige confirmação para duplicatas e para avisos de sobreposição ou de horário fora da janela diária.

### RF-09 — Gerenciar itens não alocados

**Para que serve:** organizar o que foi escolhido mas ainda não tem lugar no roteiro.

- **Descrição:** exibir os itens não alocados em duas listas: a global da viagem (sem dia preferido) e a de cada dia (com dia, sem horário), mostrando duração, restrições e um contador no cabeçalho. Permitir atribuir um item global a um dia, editar duração e restrição (RF-10) e remover.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/PER-01, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** viagem própria com ao menos um item no carrinho.
- **Pós-condições:** listas e contador atualizados; itens com dia disponíveis para a geração inteligente (RF-11) ou a alocação manual (RF-12, RF-13).
- **Fluxo principal:**
  1. O usuário abre a viagem e acessa os itens não alocados.
  2. O sistema exibe os itens globais, os de cada dia e o contador total.
  3. O usuário atribui um item global a um dia, edita a duração ou remove.
  4. O sistema atualiza as listas e o contador.
- **Fluxos alternativos:**
  1. Passo 2, carrinho vazio: informar e orientar o acesso ao Feed Explorar (RF-07).
  2. Passo 3, duração inválida: rejeitar e manter o valor anterior.

> **Situação no backend — Implementado.** [`GET /trips/{id}/cart-items`](api/trips/list-cart-items.md) devolve o contador total, a lista global e os carrinhos por dia (omitindo dias sem itens), incluindo restrições e atividades manuais devolvidas com `placeId` nulo. [`PATCH /trips/{id}/cart-items/{itemId}`](api/trips/update-cart-item.md) atribui um dia e/ou edita a duração (validando contra `1..1440` e contra eventual janela `WINDOW`). [`DELETE /trips/{id}/cart-items/{itemId}`](api/trips/delete-cart-item.md) remove o item com `204` sem alterar o roteiro nem a revisão.

### RF-10 — Definir restrições de horário

**Para que serve:** registrar limites reais de visita (horário fixo, janela) para que o roteiro gerado seja viável.

- **Descrição:** definir, para cada item do carrinho, uma restrição de horário (livre, início fixo ou janela entre dois horários) além do dia preferencial. As restrições são respeitadas na geração inteligente (RF-11) e auxiliam a montagem e a validação manual (RF-12, RF-13).
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Importante.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/PER-01, RNF/LEG-13, RNF/LEG-15.
- **Pré-condições:** item existente no carrinho; horário válido.
- **Pós-condições:** restrição salva no item; item sem restrição permanece livre.
- **Fluxo principal:**
  1. O usuário abre um item do carrinho.
  2. Escolhe o tipo de restrição e informa o horário de início ou os limites da janela.
  3. O sistema valida os horários e a compatibilidade com a duração.
  4. Salva a restrição e a indica no item.
- **Fluxos alternativos:**
  1. Passo 3, janela menor que a duração ou horário inválido: solicitar correção, sem salvar.
  2. Passo 3, horário fora do funcionamento conhecido do local: avisar e permitir manter.

> **Situação no backend — Implementado.** [`PUT /trips/{id}/cart-items/{itemId}/time-constraint`](api/trips/update-cart-item-time-constraint.md) substitui a restrição do item por `FREE`, `FIXED_START` ou `WINDOW`, validando a combinação de horários, a precisão até microssegundos e o tamanho mínimo da janela em relação à duração (`400` em caso de erro, preservando a restrição anterior). Quando o local possui horários registrados em `place_opening_hours` e a restrição extrapola o funcionamento (inclusive intervalos que fecham após a meia-noite), a restrição é salva e a resposta inclui `OUTSIDE_OPENING_HOURS` em `warnings`. Ao agendar o item pelo salvamento manual, a atividade preserva a restrição.

### RF-11 — Gerar roteiro inteligente (viagem ou dia)

**Para que serve:** montar automaticamente um roteiro viável a partir do carrinho, poupando o trabalho de ordenar e encaixar horários.

- **Descrição:** gerar o roteiro de um dia, ou distribuir os itens do carrinho global entre os dias e gerar o roteiro de cada um, ordenando por proximidade e respeitando as restrições (RF-10) e os horários de saída e retorno. Visitas e deslocamentos que excedam o retorno são sinalizados, sem sobrepor atividades; estimativas ausentes exigem revisão.
- **Atores:** Usuário autenticado proprietário; serviços de locais e rotas, quando utilizados. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-03, RNF/PER-01, RNF/PER-03, RNF/PER-04, RNF/LEG-13, RNF/LEG-14, RNF/LEG-15, RNF/ECO-01.
- **Pré-condições:** viagem própria com itens no carrinho (global ou do dia); horários de saída e retorno de cada dia (padrão ou definidos no RF-13).
- **Pós-condições:** roteiros gerados e salvos como rascunho privado, com sequência, horários e durações; violações de restrição e estimativas pendentes identificadas.
- **Fluxo principal:**
  1. O usuário solicita Distribuir toda a viagem ou Gerar roteiro do dia e confirma os horários de saída e retorno; se houver roteiro a substituir, confirma a substituição.
  2. Na distribuição, o sistema agrupa os itens globais por proximidade e os atribui aos dias com menos itens.
  3. Em cada dia, ordena as atividades respeitando as restrições e estima deslocamentos e horários.
  4. Salva os roteiros e apresenta os totais diários e os alertas.
- **Fluxos alternativos:**
  1. Passo 3, restrições incompatíveis ou tempo insuficiente: gerar mantendo a atividade e sinalizando o alerta, sem excluir itens nem exceder silenciosamente o retorno.
  2. Passo 3, deslocamento ou duração desconhecidos: marcar a estimativa como pendente e não afirmar que o dia foi validado. Falha que impeça a geração preserva o roteiro anterior.

> **Situação no backend — Não implementado.** Não há algoritmo nem integração de rotas. O banco já guarda a saída e o retorno de cada dia (`itinerary_days.departure_time`/`return_time`), o deslocamento estimado (`activities.travel_minutes`) e a pendência de estimativa (`activities.estimate_pending`). Não há estado de rascunho: a geração em transação preserva o roteiro anterior em caso de falha.

### RF-12 — Gerar roteiro manualmente

**Para que serve:** permitir que o usuário monte o dia do seu jeito, sem geração automática.

- **Descrição:** montar o roteiro de um dia definindo manualmente o horário de início e a ordem de cada atração. Cada dia da viagem tem um roteiro, criado vazio junto com a viagem, com saída às 08:00 e retorno às 20:00, alteráveis pelo RF-13. As atividades são incluídas e organizadas pelo RF-13.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/PER-01, RNF/PER-03, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** viagem com ao menos um dia; usuário com permissão de edição.
- **Pós-condições:** roteiro do dia com horários definidos manualmente, salvo como privado e disponível para gerenciamento e visualização (RF-13, RF-14, RF-15).
- **Fluxo principal:**
  1. O usuário abre um dia da viagem e escolhe montar manualmente.
  2. Seleciona as atrações e informa o horário de início de cada uma.
  3. O sistema valida os horários, calcula o término pela duração e indica sobreposições.
  4. Salva e apresenta o roteiro; ajustes seguem o RF-13.
- **Fluxo alternativo:** passo 3, horário inválido ou sobreposição: solicitar correção ou salvar somente após ciência do aviso.

> **Situação no backend — Implementado.** A viagem recebe um dia por data do período inclusivo, com roteiro vazio e horários iniciais 08:00–20:00. O proprietário pode [listar os dias](api/days/list-days.md), [consultar um dia](api/days/get-day.md) e [salvar o roteiro](api/days/save-days.md) com início, duração e ordem. A API calcula o término e devolve avisos de horário.

### RF-13 — Gerenciar e salvar atividades do roteiro

**Para que serve:** ajustar o roteiro depois de gerado ou montado: mover, trocar, remover e salvar.

- **Descrição:** o proprietário adiciona, substitui, edita, remove e reorganiza atividades entre os dias, com horários, duração e observações, inclusive devolvendo atividades aos não alocados (RF-09). Também define os horários de saída e retorno de cada dia, salva explicitamente as alterações e pode limpar o roteiro de um dia após confirmação.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-04, RNF/PER-01, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** roteiro próprio e viagem válida; atividades em dias pertencentes à viagem.
- **Pós-condições:** roteiro salvo com as alterações confirmadas ou limpo após confirmação; cancelamento preserva a versão salva.
- **Fluxo principal:**
  1. O proprietário abre o roteiro de um dia e adiciona locais do catálogo/carrinho ou atividades manuais com nome e, se conhecida, localização.
  2. Edita horários, durações e observações e os horários de saída e retorno do dia; remove, substitui ou move atividades entre dias, posições e a lista de não alocados (RF-09).
  3. O sistema valida dias, horários e durações e indica sobreposições ou excesso do intervalo.
  4. Ao confirmar Salvar, persiste e reapresenta o roteiro. Limpar o dia exige confirmação.
- **Fluxos alternativos:**
  1. Passo 3, dia fora da viagem, nome vazio, duração inválida ou saída igual ou posterior ao retorno: impedir o salvamento. Atividade manual sem coordenadas fica com localização pendente.
  2. Passo 3, sobreposição ou excesso de tempo: salvar somente após ciência do aviso. Passo 4, falha de gravação ou cancelamento preserva a versão salva.

> **Situação no backend — Implementado.** O [salvamento](api/days/save-days.md) aceita atividades manuais, do catálogo e do carrinho, movimentação entre dias e devolução aos não alocados. A alteração é atômica e exige a revisão atual. Sobreposição e horário fora da janela exigem confirmação. A [limpeza](api/days/clear-day.md) exige confirmação explícita e preserva o dia e sua janela.

### RF-14 — Visualizar roteiro em timeline e alternar modos de visualização

**Para que serve:** mostrar o dia de forma cronológica e legível, alternando entre planejamento, mapa e visão dividida.

- **Descrição:** exibir o roteiro de cada dia em uma linha do tempo, com cards agrupados e coloridos por turno (Manhã, Tarde, Noite e Madrugada), indicando horários e durações. Alternar entre os modos Planejamento (não alocados + timeline), Dividido (timeline + mapa) e Mapa (RF-15).
- **Atores:** Usuário com acesso ao roteiro. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-02, RNF/PROC-06, RNF/PER-01, RNF/PER-02, RNF/LEG-15.
- **Pré-condições:** viagem com ao menos um dia e roteiro gerado ou montado.
- **Pós-condições:** timeline exibida e modo selecionado, mantendo o mesmo dia.
- **Fluxo principal:**
  1. O usuário abre um dia da viagem.
  2. O sistema exibe a timeline ordenada e agrupada por turno, em cores distintas.
  3. O usuário seleciona Planejamento, Dividido ou Mapa.
  4. A tela é atualizada mantendo o dia e destacando, nos dois painéis, a atividade selecionada.
- **Fluxos alternativos:**
  1. Passo 2, dia sem atividades: informar e orientar a geração inteligente (RF-11) ou a montagem manual (RF-12).
  2. Passo 3, mapa indisponível: manter a timeline e permitir nova tentativa.

> **Situação no backend — Parcial.** A apresentação é do frontend. O [detalhe do dia](api/days/get-day.md) devolve as atividades em ordem de horário, com duração e término calculado.

### RF-15 — Visualizar roteiro no mapa

**Para que serve:** mostrar a distribuição geográfica do roteiro e a ordem das visitas.

- **Descrição:** apresentar no mapa os pontos do roteiro, numerados pela ordem de visita e coloridos por turno. No zoom detalhado, pinos numerados e linhas de rota; no zoom afastado, apenas os pinos. Selecionar um ponto exibe seus detalhes.
- **Atores:** Usuário com acesso ao roteiro; serviço de mapas. **Prioridade:** Essencial.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PER-01, RNF/PER-02, RNF/LEG-03, RNF/LEG-15, RNF/ECO-01.
- **Pré-condições:** roteiro próprio acessível; atividades com coordenadas.
- **Pós-condições:** mapa e lista do roteiro apresentados de forma correspondente.
- **Fluxo principal:**
  1. O usuário abre a visualização de mapa.
  2. O sistema apresenta os pontos localizados e a sequência.
  3. O usuário alterna o zoom ou seleciona um marcador.
  4. O sistema ajusta pinos e rotas ou destaca a atividade e exibe seus detalhes.
- **Fluxos alternativos:**
  1. Passo 2, ponto sem coordenadas: mantê-lo na lista e informar que não foi localizado.
  2. Passo 2, mapa indisponível: manter a consulta textual e permitir nova tentativa.

> **Situação no backend — Não implementado.** O modelo já permite obter as coordenadas da atividade ou, na falta delas, do local do catálogo (consulta de referência em [database.md](database.md#consultas-de-referência)). Não há rota.

### RF-16 — Definir preferências de viagem

**Para que serve:** personalizar o Feed Explorar segundo os interesses do viajante, sem bloquear quem não quer configurar nada.

- **Descrição:** definir, de forma opcional e por viagem, um ou mais interesses entre praias, trilhas, restaurantes, cafés, museus, pontos turísticos e vinícolas. Com preferências salvas, o Feed Explorar (RF-07) pode ser filtrado por elas; sem preferências, tudo funciona normalmente.
- **Atores:** Usuário autenticado proprietário. **Prioridade:** Desejável.
- **RNFs associados:** RNF/PROC-01, RNF/PROC-02, RNF/PROC-06, RNF/PROC-10, RNF/PROC-12, RNF/SEG-01, RNF/SEG-04, RNF/PER-01, RNF/LEG-01, RNF/LEG-05, RNF/LEG-07, RNF/LEG-15.
- **Pré-condições:** viagem existente do usuário (RF-04); lista de interesses disponível.
- **Pós-condições:** preferências salvas na viagem, ou viagem sem preferências; roteiros e carrinho preservados.
- **Fluxo principal:**
  1. O usuário abre as preferências ao cadastrar a viagem (RF-04) ou depois.
  2. Seleciona um ou mais interesses.
  3. O sistema salva e vincula à viagem.
  4. O Feed Explorar passa a oferecer o filtro pelos interesses (RF-07).
- **Fluxos alternativos:**
  1. Passo 2, nenhum interesse ou preferências removidas: salvar sem preferências, sem bloquear o uso.
  2. Passo 1, viagem de outro usuário: negar.

> **Situação no backend — Não implementado (tabelas prontas).** `interests` é a lista de referência (7 interesses, inserida pela V2), e `trip_interests` liga a viagem aos interesses escolhidos. Nenhuma linha = viagem sem preferências. Excluir a viagem remove suas preferências.

## 9. Matriz de rastreabilidade

| RF | Rotas | Documentação | Testes |
| --- | --- | --- | --- |
| RF-01 | `POST /auth/register` | [register](api/auth/register.md) | `AuthApiTest`, `RegisterTermsApiTest`, `RegisterConfiguredTermsApiTest`, `LegalPropertiesTest`, `AuthPostgresIT` |
| RF-02 | `POST /auth/login`; filtro Firebase em todas as rotas | [login](api/auth/login.md), [auth.md](auth.md) | `AuthApiTest`, `AuthPostgresIT`, `FirebaseAuthenticationFilterTest`, `FirebaseSecurityMockMvcTest`, `FirebaseTokenServiceTest`, `FirebaseAuthIntegrationTest` |
| RF-03 | `PATCH /users/me`, `GET /users/{id}` | [update-my-profile](api/users/update-my-profile.md), [get-public-profile](api/users/get-public-profile.md) | `UserApiTest`, `UserProfileApiTest` |
| RF-04 | `GET /destinations`, `POST /destinations`, `POST /trips`, `GET /trips`, `GET /trips/{id}`, `POST`/`GET /trips/{id}/itineraries`, `GET /trips/{id}/itineraries/{itineraryId}` | [search-destinations](api/destinations/search-destinations.md), [create-destination](api/destinations/create-destination.md), [create-trip](api/trips/create-trip.md), [list-trips](api/trips/list-trips.md), [get-trip](api/trips/get-trip.md), [itinerários](api/README.md) | `DestinationPostgresIT`, `DestinationClientTest`, `SearchCacheTest`, `TripApiTest`, `TripQueryApiTest`, `TripServiceTest`, `ItineraryApiTest`, `TripManagementPostgresIT`, `ItineraryManagementPostgresIT` |
| RF-05 | `PATCH /trips/{id}`, `GET /trips/{id}/delete-preview`, `DELETE /trips/{id}`, `PATCH`/`DELETE /trips/{id}/itineraries/{itineraryId}` | [update-trip](api/trips/update-trip.md), [preview-trip-deletion](api/trips/preview-trip-deletion.md), [delete-trip](api/trips/delete-trip.md), [itinerários](api/README.md) | `TripApiTest`, `TripServiceTest`, `ItineraryApiTest`, `TripManagementPostgresIT`, `ItineraryManagementPostgresIT`, `DatabaseMigrationIT` |
| RF-06 | `GET /trips/{id}/places`; `ExternalPlaceClient` (sem rota de detalhe) | [list-trip-places](api/trips/list-trip-places.md) | `TripPlacesApiTest`, `PlaceRepositoryPostgresIT`, `ExternalPlaceClientTest` |
| RF-07 | `GET /trips/{id}/explore` | [Feed Explorar](api/trips/explore-trip.md) | `ExploreServiceTest`, `ExploreApiTest`, `ExternalPlaceClientTest` |
| RF-08 | `POST /trips/{id}/cart-items` | [Incluir atração](api/trips/add-cart-item.md) | `TripCartServiceTest`, `TripCartControllerTest`, `PlanningApiExceptionHandlerTest` |
| RF-09 | `GET /trips/{id}/cart-items`, `PATCH`/`DELETE /trips/{id}/cart-items/{itemId}` | [Listar](api/trips/list-cart-items.md), [Editar](api/trips/update-cart-item.md), [Remover](api/trips/delete-cart-item.md) | `TripCartServiceTest`, `TripCartControllerTest`, `TripCartPostgresIT`, `DatabaseMigrationIT` |
| RF-10 | `PUT /trips/{id}/cart-items/{itemId}/time-constraint` | [Restrição de horário](api/trips/update-cart-item-time-constraint.md) | `TripCartServiceTest`, `TripCartControllerTest`, `TripCartPostgresIT`, `DatabaseMigrationIT` |
| RF-11, RF-15–RF-16 | — (só esquema) | [database.md](database.md) | `DatabaseMigrationIT` |
| RF-12, RF-13 | `GET`/`PUT /trips/{id}/days`, `GET /trips/{id}/days/{dayId}`, `DELETE /trips/{id}/days/{dayId}/activities` | [Roteiros diários](api/README.md) | `TripManagementPostgresIT`, `DatabaseMigrationIT` |
| RF-14 | `GET /trips/{id}/days/{dayId}` (dados para apresentação) | [Detalhe do dia](api/days/get-day.md) | `TripManagementPostgresIT` |

## 10. Regras de negócio

| ID | Regra | RFs | Situação no backend |
| --- | --- | --- | --- |
| RN-01 | Credenciais e senhas ficam apenas no Firebase; o backend nunca as recebe nem armazena. | RF-01, RF-02 | Aplicada |
| RN-02 | E-mail e nome de usuário são únicos, sem diferenciar maiúsculas e minúsculas. O e-mail vem do token Firebase, não do cliente. | RF-01 | Aplicada |
| RN-03 | Toda funcionalidade de criação ou interação exige sessão válida. | RF-02 | Aplicada: todas as rotas exigem token |
| RN-04 | O e-mail nunca aparece no perfil público. | RF-03 | Aplicada |
| RN-05 | Viagens são privadas: só o proprietário consulta, edita, exclui e planeja. | RF-04, RF-05, RF-07–RF-13, RF-16 | Aplicada nas rotas de viagem existentes |
| RN-06 | A duração da viagem é inclusiva (`fim − início + 1`), e o término não pode preceder o início. | RF-04 | Aplicada |
| RN-07 | Mudar o período não pode deixar planejamento de fora; o usuário realoca ou remove antes. | RF-05 | Aplicada para itinerários (`409` + trigger) |
| RN-08 | A exclusão de viagem exige confirmação e remove roteiros e itens de carrinho vinculados. | RF-05 | Aplicada (cascata até atividades) |
| RN-09 | Não inventar locais, horários, preços ou disponibilidade; dados ausentes são sinalizados como "Não informado". | RF-06, RF-07, RF-11 | O feed sinaliza campos indisponíveis com nulos ou listas vazias; os horários padrão por tipo vêm marcados com `openingHoursEstimated` |
| RN-10 | Um local não é duplicado na mesma viagem sem confirmação. | RF-08 | Aplicada na inclusão de atrações |
| RN-11 | Item sem dia vai para o carrinho global; com dia, para o carrinho do dia; com dia e horário, para o roteiro do dia. | RF-08, RF-09 | Aplicada na inclusão de atrações |
| RN-12 | A janela de uma restrição não pode ser menor que a duração da visita. | RF-10 | Garantida por CHECK |
| RN-13 | Cada dia tem horário de saída (padrão 08:00) e de retorno (padrão 20:00); a saída deve ser anterior ao retorno. | RF-11, RF-12, RF-13 | Garantida pelo banco (padrões + CHECK) |
| RN-14 | A geração inteligente nunca exclui itens nem excede silenciosamente o horário de retorno; falha preserva o roteiro anterior. | RF-11 | — |
| RN-15 | Sobreposição de atividades só é salva após ciência do aviso. | RF-12, RF-13 | Aplicada no salvamento manual |
| RN-16 | Preferências são opcionais e nunca bloqueiam o uso da viagem. | RF-16 | Modelada (`trip_interests` opcional) |

## 11. Requisitos não funcionais

Os RFs citam códigos `RNF/PROC-*` (processo), `RNF/SEG-*` (segurança), `RNF/PER-*` (desempenho), `RNF/LEG-*` (legais) e `RNF/ECO-*` (econômicos). Suas definições estão no documento de requisitos da equipe e **não foram transcritas para este repositório**. Não presuma o conteúdo de um RNF pelo código. Pergunte à equipe ou acrescente a definição aqui quando ela for necessária.

## 12. Questões em aberto e divergências

| ID | Questão ou divergência | RFs |
| --- | --- | --- |
| Q-01 | **Resolvida.** Como o destino da viagem se relaciona com as paradas (`itineraries`)? O destino é opcional, fica em `trips.destination_id` e não cria uma parada. | RF-04 |
| Q-03 | **Resolvida.** Qual versão dos termos o frontend deve enviar? Cada documento tem uma única versão, `1.0`, fixa no frontend e configurada no backend. | RF-01 |
| Q-04 | O perfil tem `phone`, que não está no RF-03. Fica ou sai? Também não há `GET /users/me`. | RF-01, RF-03 |
| Q-08 | Qual será a fonte do detalhe? O nível de preço 1–4 basta para "custos"? | RF-06 |
| Q-09 | Quais serviços de rotas e mapas serão usados para deslocamentos (RF-11) e mapa (RF-15)? | RF-11, RF-15 |
| Q-10 | `GET /users/{id}` exige token, mas não exige que o solicitante tenha perfil. É o comportamento desejado? | RF-03 |
| Q-11 | As definições dos RNFs não estão no repositório. | Todos |

## 13. Origem das informações

- **Documento de requisitos da equipe**, seção 4.2.1 "Especificação dos Requisitos", versão final com `RF-01`–`RF-16` (inclui RF-16 e os horários de saída e retorno), após a revisão de requisitos de 17/11 registrada em ata. Os textos dos RFs da seção 8 são uma transcrição fiel e compacta dessa versão.
- **Descrição original do projeto** (contexto e quadros de problema), mantida nas seções 2 e 3.
- **Código deste repositório** (branch `development`, dezembro de 2026, incluindo o PR #26 de viagens e itinerários): fonte dos blocos "Situação no backend".
- A prototipação das telas (Figma e protótipo executável com dados simulados) é referência externa da equipe e não está versionada aqui.

Versões anteriores deste documento usavam os identificadores `RF-001`–`RF-012`, hoje descartados. Não reutilize esses números.

## 14. Manutenção

- Preserve os identificadores `RF-01`–`RF-16`. Um RF novo recebe o próximo número livre.
- Ao implementar ou alterar uma rota, atualize o bloco **Situação no backend** do RF, o quadro-resumo (seção 7) e a matriz (seção 9) no mesmo PR, junto com `docs/api/` e `openapi.yaml`.
- Ao resolver uma questão da seção 12, remova-a e registre a decisão no RF ou na regra de negócio correspondente.
