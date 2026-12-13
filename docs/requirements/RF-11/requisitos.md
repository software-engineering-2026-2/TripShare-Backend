# Plano de implementação — RF-11: itens não alocados

**Estado:** proposta, aguardando as decisões abaixo. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-11--gerenciar-itens-não-alocados)

## Objetivo

Permitir que o usuário veja e organize as atrações que escolheu, mas ainda não colocou no roteiro. Hoje `POST /trips/{id}/cart-items` inclui um item, mas nenhuma rota o lista, edita ou remove.

Nenhuma migration é necessária. A tabela `cart_items` já existe. Este plano não depende de outros RFs e deve vir antes do RF-12, do RF-13 e do RF-16, que precisam da listagem.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D09-1 | Um item com dia pode voltar ao carrinho global? | Não nesta entrega. O RF só prevê atribuir um item global a um dia. No PATCH, `null` preserva o valor, como no resto da API. | É preciso uma forma explícita de retirar o dia, por exemplo `clearDay: true`. |
| D09-2 | A lista é paginada? | Não. O carrinho de uma viagem é pequeno, e a tela precisa das duas listas completas. | Paginar exige separar a lista global da lista de cada dia. |

## Contrato

**`GET /trips/{id}/cart-items`** — devolve as duas listas e o contador. Os dias sem itens não aparecem. Os itens vêm em ordem de inclusão.

```json
{
  "unallocatedCount": 2,
  "global": [
    {
      "id": "80000000-0000-0000-0000-000000000002",
      "dayId": null,
      "placeId": null,
      "name": "Mirante do pôr do sol",
      "description": null,
      "latitude": null,
      "longitude": null,
      "durationMinutes": 60,
      "timeConstraint": "WINDOW",
      "constraintStart": "17:00:00",
      "constraintEnd": "19:00:00"
    }
  ],
  "days": [
    {
      "dayId": "50000000-0000-0000-0000-000000000004",
      "date": "2030-01-13",
      "items": [{"id": "80000000-0000-0000-0000-000000000001", "name": "Vôlei de praia", "durationMinutes": 60}]
    }
  ]
}
```

O item do dia está resumido no exemplo; os campos são os mesmos da lista global. Carrinho vazio retorna `200` com listas vazias e contador zero.

**`PATCH /trips/{id}/cart-items/{itemId}`** — aceita `dayId` e `durationMinutes`, ambos opcionais. Retorna `200` com o item e `unallocatedCount`.

**`DELETE /trips/{id}/cart-items/{itemId}`** — retorna `204`. O RF não pede confirmação.

| Situação | Resposta |
| --- | --- |
| Duração fora de 1 a 1440 minutos | `400`; o valor anterior é mantido |
| Duração maior que a janela de restrição do item | `400`; o valor anterior é mantido |
| Viagem de outro usuário | `403` |
| Item ou dia inexistente, ou de outra viagem | `404` |

## Tarefas

1. Criar a consulta em `CartItemRepository`, carregando o dia e o local junto com os itens, para não fazer uma consulta por item.
2. Criar o DTO de listagem e acrescentar `constraintStart` e `constraintEnd` a `CartEntry`. É uma adição compatível na resposta de `POST /cart-items`.
3. Corrigir `CartEntry.from`, que falha quando o item não tem local. Isso acontece com uma atividade manual devolvida ao carrinho.
4. Criar em `CartItem` os métodos para mudar o dia e a duração.
5. Adicionar listagem, edição e remoção a `TripCartService` e `TripCartController`. As escritas usam `ownedTripForUpdate`, como a inclusão, para não concorrer com o salvamento do roteiro.
6. Validar a duração contra a janela antes de gravar. Hoje só o banco recusa, e a resposta seria `500`.

## Critérios de aceite

- [ ] Itens sem dia aparecem na lista global, e itens com dia, na lista do dia correspondente.
- [ ] O contador é igual à soma das duas listas e ao `unallocatedCount` de `POST /cart-items`.
- [ ] Atribuir um dia move o item da lista global para a do dia, sem alterar o contador.
- [ ] Duração inválida ou maior que a janela retorna `400` e mantém o valor anterior.
- [ ] Remover um item diminui o contador e não altera o roteiro.
- [ ] Uma atividade manual devolvida ao carrinho aparece na lista, com `placeId` nulo.
- [ ] Usuário sem acesso à viagem recebe `403` nas três rotas.

## Atenção

- Mudar o carrinho não altera a `revision` do roteiro, como já ocorre na inclusão.
- `DailyItineraryService` só agenda um item no dia ao qual ele está atribuído. Para agendá-lo em outro dia, o usuário precisa antes mudar o dia por este PATCH.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, as páginas novas das três operações em `docs/api/trips/`, [`add-cart-item.md`](../../api/trips/add-cart-item.md) e o índice [`docs/api/README.md`](../../api/README.md) atualizados. São três operações a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-11, quadro-resumo e matriz de rastreabilidade.

## Fora deste plano

- Definir a restrição de horário do item (RF-12). A listagem apenas a exibe.
- Agendar um item no roteiro, que já é feito por `PUT /trips/{id}/days`.
