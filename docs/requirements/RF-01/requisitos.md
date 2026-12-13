# Plano de implementação — RF-01: aceite dos termos

**Estado:** proposta, aguardando as decisões abaixo. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `5fff7fa`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-01--cadastrar-usuário) · [Visão geral dos planos](../essential-rfs-implementation-plan.md)

## Objetivo

Receber e gravar, no cadastro, o aceite dos Termos de Uso e da Política de Privacidade. É a lacuna que mantém o RF-01 parcial no backend.

Nenhuma migration é necessária. A V2 já criou `terms_acceptances`. Este plano não depende dos outros RFs e pode ser implementado em paralelo.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita. Os códigos são os mesmos da visão geral.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D2 | Quem define a versão vigente dos termos? (Q-03) | O backend, por configuração. O frontend envia a versão do texto que exibiu, e o backend recusa versões diferentes. | Aceitar qualquer versão enviada, sem garantia de que é a vigente. |

## Contrato

`POST /auth/register` ganha dois campos:

```json
{
  "uuid": "firebase-uid-alex",
  "username": "alex",
  "name": "Alex Lima",
  "termsOfUseVersion": "1.0",
  "privacyPolicyVersion": "1.0"
}
```

| Situação | Resposta |
| --- | --- |
| Versões iguais às vigentes | `201`; grava o perfil e os dois aceites |
| Versão ausente ou diferente da vigente | `400` com `Current terms must be accepted`; nada é gravado |

## Tarefas

1. Configurar `app.legal.terms-of-use-version` e `app.legal.privacy-policy-version`, com variáveis de ambiente, em `application.properties`, `.env.example` e `docker-compose.yaml`. O banco limita a versão a 20 caracteres.
2. Adicionar os campos a `RegisterRequest` **sem** `@NotBlank`. Com a anotação, a resposta seria o genérico `Invalid request body`, e o frontend não saberia que precisa pedir o aceite.
3. Adicionar `TERMS_NOT_ACCEPTED` a `AuthException` e mapeá-lo em `ApiExceptionHandler`.
4. Criar `TermsAcceptance.create(...)` e `TermsAcceptanceRepository`.
5. Em `AuthService.register`, validar as versões e gravar os dois aceites na transação do perfil. A data vem do servidor.
6. Limitar `bio` a 500 e `hometown` a 120 caracteres no cadastro, como já ocorre em `PATCH /users/me`. Hoje o cadastro não tem limite, embora o RF-01 preveja essa recusa.
7. Atualizar os oito arquivos de teste que chamam `/auth/register` ou constroem `RegisterRequest`.

## Critérios de aceite

- [ ] Cadastro válido grava exatamente dois registros em `terms_acceptances`, com documento, versão e data.
- [ ] Versão ausente, vazia ou antiga retorna `400`, sem criar `auth` nem `users`.
- [ ] Cadastro duplicado continua retornando `409`, sem novos aceites.
- [ ] Se a gravação do aceite falhar, o perfil é revertido (teste com PostgreSQL).

## Atenção

- **Quebra de contrato:** o cadastro do frontend atual deixará de funcionar. Publicar as duas partes juntas.
- **Contas existentes:** não têm aceite registrado. Pedir um novo aceite a elas, ou quando a versão mudar, está fora do texto do RF-01 e precisa de decisão própria.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml` e [`docs/api/auth/register.md`](../../api/auth/register.md) atualizados. Nenhuma rota nova.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-01, quadro-resumo, matriz de rastreabilidade e questão Q-03 resolvida.

## Fora deste plano

- Textos dos termos e a tela de aceite, que são da equipe e do frontend.
- Novo aceite para contas existentes ou em mudança de versão.
