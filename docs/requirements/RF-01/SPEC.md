# SPEC — RF-01: aceite dos termos no cadastro
Versão: v2 | Status: APROVADA

## Objetivo
Fazer o cadastro do TripShare exigir e registrar o aceite dos Termos de Uso e da Política de Privacidade por quem cria uma conta. Hoje o backend cria a conta sem receber nem guardar esse aceite.

## Contexto
Os IDs `RF-xx` e `RNF-xx` abaixo valem somente dentro desta SPEC. A task corresponde ao requisito de produto "RF-01 — Cadastrar usuário", citado aqui sempre como "RF-01 de produto".

Comportamento atual de `POST /auth/register`:

- Exige um ID token do Firebase em `Authorization: Bearer <token>`. O e-mail vem do token, não do corpo.
- Recebe um corpo JSON com `uuid`, `username` e `name` (obrigatórios) e `phone`, `bio` e `hometown` (opcionais).
- Em caso de sucesso, grava em uma única transação a identidade (tabela `auth`) e o perfil (tabela `users`) e retorna `201` com o perfil.
- UID, e-mail ou `username` já cadastrado retorna `409`.
- Corpo ilegível ou campo fora das validações retorna `400` com a mensagem genérica `Invalid request body`.
- `bio` e `hometown` não têm limite de tamanho no cadastro. Na edição do perfil (`PATCH /users/me`), os limites são 500 e 120 caracteres, e excedê-los retorna `400` com `Invalid request body`.

Os erros usam o formato `{"status": <código HTTP>, "message": "<mensagem>"}`.

A tabela `terms_acceptances` (PostgreSQL) já existe e ainda não é usada pelo cadastro:

- Cada linha guarda o usuário, o documento (`TERMS_OF_USE` ou `PRIVACY_POLICY`), a versão aceita (texto não vazio, até 20 caracteres) e a data do aceite.
- Um usuário não pode ter duas linhas com o mesmo documento e a mesma versão.

Cada documento tem uma única versão, chamada aqui de "versão do documento". O valor inicial é `1.0` para os dois. Não existem versões antigas, futuras ou simultâneas do mesmo documento. O frontend mantém esses valores fixos no próprio código, e o backend os lê da configuração (RNF-02).

## Requisitos funcionais
- RF-01: `POST /auth/register` recebe no corpo JSON dois campos de texto novos: `termsOfUseVersion` (versão aceita dos Termos de Uso) e `privacyPolicyVersion` (versão aceita da Política de Privacidade). O cadastro só é concluído se cada campo for exatamente igual à versão do documento correspondente. Espaços nas pontas não são removidos antes da comparação. A resposta `201` continua igual à atual e não inclui os aceites.
  Critério de aceite: com as duas versões em `1.0`, um cadastro válido que envia `"1.0"` nos dois campos retorna `201` com os mesmos campos de resposta de hoje; o mesmo cadastro com `" 1.0 "` em um dos campos é recusado conforme RF-03.

- RF-02: O cadastro concluído registra um aceite para cada documento, com a versão aceita e a data definida pelo servidor.
  Critério de aceite: após um cadastro válido, existem exatamente duas linhas em `terms_acceptances` para o novo usuário, uma `TERMS_OF_USE` e uma `PRIVACY_POLICY`, cada uma com a versão enviada e a data preenchida pelo servidor.

- RF-03: Se qualquer uma das duas versões estiver ausente, for `null`, estiver vazia ou for diferente da versão do documento, o cadastro é recusado com `400` e a mensagem `Current terms must be accepted`, que distingue esse caso do erro genérico de corpo inválido.
  Critério de aceite: com os demais dados válidos, cada um desses quatro casos, testado em cada um dos dois campos, retorna `400` com exatamente essa mensagem, e nenhuma linha é criada em `auth`, `users` ou `terms_acceptances`.

- RF-04: Um cadastro com as versões corretas, mas com UID, e-mail ou `username` já cadastrado, continua retornando `409` e não registra aceites.
  Critério de aceite: em três testes separados, repetir somente o UID, somente o e-mail e somente o `username` de uma conta existente retorna `409`, e a quantidade de linhas em `terms_acceptances` não muda.

- RF-05: O cadastro recusa `bio` com mais de 500 caracteres e `hometown` com mais de 120, com a mesma resposta usada na edição do perfil.
  Critério de aceite: com os demais dados válidos, `bio` com 501 caracteres ou `hometown` com 121 retorna `400` com `Invalid request body`, sem criar a conta; com 500 e 120 caracteres, o cadastro retorna `201`.

- RF-06: Quando a requisição tem mais de um problema, a resposta segue esta ordem: corpo inválido, depois termos não aceitos, depois dados já cadastrados.
  Critério de aceite: `bio` com 501 caracteres e `termsOfUseVersion` ausente retorna `400` com `Invalid request body`; `termsOfUseVersion` ausente e `username` já cadastrado retorna `400` com `Current terms must be accepted`.

- RF-07: Um campo de versão enviado com tipo JSON diferente de texto segue a conversão que o backend já aplica aos outros campos de texto. Objeto ou lista torna o corpo inválido. Número ou booleano é convertido em texto e comparado conforme RF-01.
  Critério de aceite: com a versão do documento em `1.0`, enviar `{}` ou `["1.0"]` retorna `400` com `Invalid request body`; enviar `true` ou o número `1` retorna `400` com `Current terms must be accepted`; enviar o número `1.0` é aceito.

## Requisitos não funcionais
- RNF-01: Atomicidade. Identidade, perfil e os dois aceites são gravados juntos ou nenhum deles é gravado.
  Critério de aceite: em teste com PostgreSQL, uma falha provocada na gravação de um aceite não deixa linhas novas em `auth`, `users` ou `terms_acceptances`.

- RNF-02: Configuração. A versão de cada documento é definida por uma propriedade, com valor inicial `1.0`, que pode ser alterada por variável de ambiente, sem mudança de código:
  - Termos de Uso: propriedade `app.legal.terms-of-use-version`, variável `APP_LEGAL_TERMS_OF_USE_VERSION`.
  - Política de Privacidade: propriedade `app.legal.privacy-policy-version`, variável `APP_LEGAL_PRIVACY_POLICY_VERSION`.

  Se a variável de ambiente não for definida, vale o valor inicial `1.0`. Se a propriedade estiver ausente, vazia, só com espaços ou com mais de 20 caracteres, a configuração é rejeitada e a aplicação não inicia.
  Critério de aceite: testes automatizados verificam que, sem as variáveis, as versões são `1.0`; que iniciar com outro valor faz o cadastro aceitar esse valor e recusar `1.0`; e que a aplicação não inicia com cada um dos quatro valores inválidos, em cada propriedade. `application.properties`, `.env.example` e `docker-compose.yaml` contêm as duas configurações.

- RNF-03: Banco de dados. A entrega usa o esquema existente, sem criar nem alterar migrations.
  Critério de aceite: nenhum arquivo do diretório de migrations é criado ou modificado.

- RNF-04: Testes. Os testes existentes que fazem cadastro são adaptados ao novo contrato, e há testes automatizados para todos os critérios de RF-01 a RF-07, RNF-01 e RNF-02.
  Critério de aceite: com Java 17, `./mvnw test` e `./mvnw -Pdatabase-it verify`, executados em `trip.share/`, terminam sem falhas.

- RNF-05: Documentação. O contrato documentado corresponde ao comportamento entregue.
  Critério de aceite: `docs/openapi.yaml` e `docs/api/auth/register.md` descrevem os dois campos novos, os limites de `bio` e `hometown` e o erro `Current terms must be accepted`. Em `docs/especificacao-do-projeto.md`, o RF-01 de produto aparece como "Implementado" no quadro-resumo e no bloco de situação, a matriz de rastreabilidade inclui os testes novos, e a questão Q-03 (qual versão dos termos o frontend deve enviar) aparece como resolvida, com a decisão: versão única por documento, `1.0`, fixa no frontend e configurada no backend.

## Fora de escopo
- Escrever os textos dos Termos de Uso e da Política de Privacidade.
- Criar a tela de aceite ou alterar o frontend. O cadastro do frontend atual deixará de funcionar com esta mudança, então as duas partes precisam ser publicadas juntas.
- Pedir ou registrar aceite de contas que já existem.
- Gerenciar mais de uma versão por documento ou pedir novo aceite a usuários já cadastrados.
- Criar rotas novas, inclusive para o frontend consultar a versão dos documentos.

## Questões em aberto
Nenhuma.

## Histórico
- v1: versão inicial
- v2: respostas do usuário às perguntas Q1 a Q11 da revisão da v1.
  - Q1: cada documento tem uma única versão; o conceito de "versão vigente" foi retirado (Contexto, RF-01, RF-03, Fora de escopo).
  - Q2, Q3 e Q4: valor inicial `1.0`, rejeição de configuração inválida e nomes das variáveis de ambiente (RNF-02).
  - Q5: ordem de precedência dos erros (RF-06, novo).
  - Q6 e Q7: comparação exata, sem remover espaços, e resposta `201` inalterada (RF-01).
  - Q8: tratamento de tipos JSON diferentes de texto (RF-07, novo).
  - Q9: versão fixa no código do frontend (Contexto, Fora de escopo).
  - Q10: RF-01 de produto como "Implementado" e Q-03 registrada como resolvida (RNF-05).
  - Q11: testes separados por tipo de duplicidade (RF-04) e testes automatizados da configuração (RNF-02, RNF-04).
- v2 aprovada pelo usuário em 12 de dezembro de 2026, sem mudanças após a segunda revisão.
