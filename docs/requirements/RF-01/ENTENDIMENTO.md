# Entendimento da SPEC — RF-01: aceite dos termos no cadastro (versão lida: v2)

## 1. Objetivo em uma frase
Fazer `POST /auth/register` só criar a conta quando o corpo trouxer as versões configuradas dos Termos de Uso e da Política de Privacidade, gravando os dois aceites junto com a conta.

## 2. Requisitos como entendi
| ID | O que entendi (com minhas palavras) | Como eu testaria |
|----|-------------------------------------|------------------|
| RF-01 | O corpo ganha `termsOfUseVersion` e `privacyPolicyVersion`. Cada um precisa ser idêntico, sem trim, à versão configurada do seu documento. O `201` não muda. | Cadastro válido com `"1.0"` nos dois campos: `201` com os mesmos campos de hoje. Repetir com `" 1.0 "` em cada campo: `400` com `Current terms must be accepted`. |
| RF-02 | Cada cadastro concluído gera um aceite por documento, com a versão aceita e a data do servidor. | Após o `201`, consultar `terms_acceptances` pelo usuário: exatamente duas linhas, uma por documento, versão `1.0` e data preenchida. |
| RF-03 | Versão ausente, `null`, vazia ou diferente em qualquer dos campos recusa o cadastro com `400` e `Current terms must be accepted`. | Oito casos (quatro valores em dois campos): conferir status, mensagem exata e contagem de linhas inalterada em `auth`, `users` e `terms_acceptances`. |
| RF-04 | Com versões corretas, UID, e-mail ou `username` repetido continua em `409` e não grava aceite. | Três testes, cada um repetindo só um dos dados: `409` e contagem de `terms_acceptances` inalterada. |
| RF-05 | O cadastro passa a limitar `bio` a 500 caracteres e `hometown` a 120. | 501 e 121, em separado: `400` com `Invalid request body` e nenhuma conta criada. 500 e 120: `201`. |
| RF-06 | Com vários problemas, vale a ordem: corpo inválido, termos não aceitos, dados já cadastrados. | Os dois pares do critério, mais `bio` com 501 caracteres e `username` repetido: `400` com `Invalid request body`. |
| RF-07 | Objeto ou lista em campo de versão é corpo inválido. Número ou booleano vira texto e é comparado. | Em cada campo: `{}` e `["1.0"]` retornam `Invalid request body`; `true` e `1` retornam `Current terms must be accepted`; o número `1.0` retorna `201`. |
| RNF-01 | Identidade, perfil e os dois aceites ficam na mesma transação. | Com PostgreSQL, provocar falha na gravação de um aceite e conferir que nenhuma das três tabelas ganhou linhas. |
| RNF-02 | Cada versão vem de uma propriedade, alterável por variável de ambiente, com padrão `1.0`. Valor inválido impede a aplicação de iniciar. | Iniciar o contexto sem variáveis (`1.0`), com outro valor (aceita o novo, recusa `1.0`) e com cada um dos quatro valores inválidos por propriedade (não inicia). Conferir os três arquivos citados. |
| RNF-03 | Usar a tabela existente, sem tocar em migrations. | O diff da entrega não contém arquivos do diretório de migrations. |
| RNF-04 | Adaptar os testes de cadastro existentes e cobrir os critérios de RF-01 a RF-07, RNF-01 e RNF-02. | Com Java 17, em `trip.share/`, rodar `./mvnw test` e `./mvnw -Pdatabase-it verify` sem falhas. |
| RNF-05 | Atualizar OpenAPI, página do endpoint e especificação do projeto. | Conferir, item a item, o que o critério lista nos três documentos. |

## 3. Premissas que precisei assumir
- P1: token ausente ou inválido continua com a resposta atual e é avaliado antes de tudo o que RF-06 ordena (afeta: RF-06). Se estiver errada: muda a ordem das verificações e a resposta quando o token e o corpo têm problemas.
- P2: a relação entre o `uuid` do corpo e o UID do token não muda, e "UID já cadastrado" se refere ao valor usado hoje (afeta: RF-04, RF-06). Se estiver errada: é preciso incluir essa verificação e testes para ela.
- P3: os limites de `bio` e `hometown` contam caracteres como a edição do perfil conta, inclusive em emojis e espaços nas pontas (afeta: RF-05). Se estiver errada: muda a validação, e o mesmo texto pode passar em uma rota e falhar na outra.
- P4: a data do aceite pode vir do relógio da aplicação ou do banco, e as duas linhas não precisam ter o mesmo instante (afeta: RF-02). Se estiver errada: muda quem preenche a data e o teste precisa comparar os valores.
- P5: a conversão de número em texto preserva a escrita enviada, de modo que o número `1.10` vira `"1.10"`, e não `"1.1"` (afeta: RF-07). Se estiver errada: versões terminadas em zero podem ser recusadas quando enviadas como número.

## 4. Ambiguidades e contradições
- A1: RNF-02 — variável de ambiente definida, mas vazia. Leitura 1: a propriedade fica vazia e a aplicação não inicia. Leitura 2: o `docker-compose.yaml` trata vazio como não definido e aplica `1.0`, então a aplicação inicia. A SPEC não diz se o comportamento deve ser igual nos dois modos de execução.
- A2: RNF-02, RF-01 — versão configurada com espaços nas pontas, como `" 1.0 "`. Leitura 1: é válida e o cadastro exige os mesmos espaços. Leitura 2: é normalizada para `1.0` ou rejeitada. A regra de não remover espaços está escrita em RF-01, no contexto do campo recebido, e RNF-02 só rejeita o valor formado apenas por espaços.
- A3: RNF-01 — resposta HTTP quando a gravação de um aceite falha. Leitura 1: erro interno (`500`). Leitura 2: `409`, se a falha for uma violação de restrição do banco tratada como dado já cadastrado. O critério só verifica as linhas, então as duas passam.
- A4: RNF-02, RNF-04 — "iniciar com outro valor". Leitura 1: o teste define a propriedade diretamente. Leitura 2: o teste precisa passar pela variável de ambiente. Na leitura 1, um nome de variável ligado de forma errada não seria detectado.
- A5: RNF-04, RNF-02 — "testes automatizados para todos os critérios" inclui, ao pé da letra, a presença das configurações em `application.properties`, `.env.example` e `docker-compose.yaml`. Leitura 1: exige um teste automatizado que leia esses arquivos. Leitura 2: basta conferir na revisão.

## 5. Fora de escopo (como entendi)
- Redigir os textos dos dois documentos.
- Criar a tela de aceite ou mudar o frontend. O cadastro atual do frontend vai parar de funcionar até as duas partes serem publicadas juntas.
- Pedir ou registrar aceite de contas existentes, inclusive quando a versão configurada mudar.
- Manter mais de uma versão por documento.
- Criar rotas novas, inclusive para consultar a versão.

## 6. Perguntas para o autor
- Q1: Variável de ambiente definida como vazia deve impedir a inicialização também pelo `docker-compose.yaml`, ou ali deve valer `1.0`? (A1)
- Q2: Versão configurada com espaços nas pontas deve ser aceita como está, normalizada ou rejeitada? (A2)
- Q3: Qual status e qual mensagem o cliente recebe quando a gravação de um aceite falha? (A3)
- Q4: O teste de RNF-02 precisa provar que as variáveis de ambiente funcionam, ou basta alterar a propriedade? (A4)
- Q5: A presença das configurações nos três arquivos precisa de teste automatizado? (A5)
- Q6: Os erros de token, e uma eventual divergência entre o `uuid` e o UID do token, mantêm o comportamento atual? Em que posição entram na ordem de RF-06? (P1, P2)

## 7. Veredito
PRECISA DE AJUSTE — o fluxo principal está claro e testável, mas a SPEC não define o tratamento de variável vazia ou com espaços (RNF-02) nem a resposta quando a gravação do aceite falha (RNF-01).
