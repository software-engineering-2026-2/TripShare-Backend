# Plano de implementação — RF-12: restrições de horário

**Estado:** proposta, aguardando as decisões abaixo. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-12--definir-restrições-de-horário)

## Objetivo

Permitir que o usuário registre, em um item do carrinho, um horário fixo ou uma janela de visita. Hoje todo item novo entra como livre (`FREE`), e nenhuma rota muda isso.

Nenhuma migration é necessária. As colunas `time_constraint`, `constraint_start` e `constraint_end` já existem em `cart_items` e `activities`. Este plano deve vir depois do RF-11, que lista os itens e suas restrições.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D10-1 | O aviso de horário fora do funcionamento usa os horários estimados por tipo de local? | Não. O RF fala em "funcionamento conhecido", então só valem os registros de `place_opening_hours`. | Usar a estimativa gera mais avisos, mas alguns serão falsos. |
| D10-2 | A restrição de uma atividade já agendada pode ser editada? | Não. O RF trata do item do carrinho. Para mudá-la, o usuário devolve a atividade ao carrinho. | O salvamento do roteiro teria de receber e validar a restrição. |

## Contrato

**`PUT /trips/{id}/cart-items/{itemId}/time-constraint`** — substitui a restrição inteira. Retorna `200` com o item e os avisos.

```json
{"type": "WINDOW", "start": "14:00", "end": "17:00"}
```

| `type` | `start` | `end` |
| --- | --- | --- |
| `FREE` | Ausente | Ausente |
| `FIXED_START` | Obrigatório | Ausente |
| `WINDOW` | Obrigatório | Obrigatório, depois de `start` |

```json
{
  "cartItem": {
    "id": "80000000-0000-0000-0000-000000000002",
    "durationMinutes": 60,
    "timeConstraint": "WINDOW",
    "constraintStart": "14:00:00",
    "constraintEnd": "17:00:00"
  },
  "warnings": ["OUTSIDE_OPENING_HOURS"]
}
```

O item está resumido no exemplo; os campos são os mesmos da listagem do RF-11. O aviso não impede a gravação: o RF manda avisar e permitir manter.

| Situação | Resposta |
| --- | --- |
| Horário ausente, sobrando ou malformado para o tipo | `400`; a restrição anterior é mantida |
| Janela menor que a duração do item | `400`; a restrição anterior é mantida |
| Viagem de outro usuário | `403` |
| Item inexistente ou de outra viagem | `404` |

**Quando avisar:**

1. Local sem horários registrados, ou item sem local: nunca avisa.
2. Item com dia: compara com os horários daquele dia da semana.
3. Item sem dia: avisa somente se nenhum dia da viagem comportar a restrição.

## Tarefas

1. Criar o DTO de entrada e validar a combinação de tipo e horários antes de construir `TimeConstraint`. O construtor lança `IllegalArgumentException`, que viraria `500`.
2. Validar a janela contra a duração no serviço. Hoje só o banco recusa.
3. Recusar horários com precisão maior que microssegundos, com `ItineraryTiming.hasMicrosecondPrecision`, como nas demais rotas.
4. Criar em `CartItem` o método para trocar a restrição.
5. Criar um repositório para `PlaceOpeningHours`, se o RF-08 ainda não o tiver criado, e a verificação do funcionamento. Considerar locais que fecham depois da meia-noite (`closes_at` menor que `opens_at`).
6. Adicionar a operação a `TripCartService` e `TripCartController`, usando `ownedTripForUpdate`.

## Critérios de aceite

- [ ] Os três tipos são gravados e aparecem na listagem do RF-11.
- [ ] Voltar para `FREE` limpa os dois horários.
- [ ] Cada combinação inválida da tabela de tipos retorna `400` e mantém a restrição anterior.
- [ ] Janela igual à duração é aceita, e um minuto menor é recusada.
- [ ] Restrição fora do horário registrado é gravada e devolve `OUTSIDE_OPENING_HOURS`.
- [ ] Local sem horário registrado não gera aviso.
- [ ] Ao agendar o item, a atividade mantém a restrição.

## Atenção

- **O aviso quase não aparecerá por enquanto.** `place_opening_hours` só é preenchida pelo seed, porque os horários do Foursquare são um campo pago que não é solicitado.
- O salvamento manual já recusa com `400` uma atividade que viole sua restrição. Depois desta entrega, isso passa a acontecer com dados criados pelo usuário, e o frontend precisa tratar a mensagem `Activity scheduling violates its time constraint`.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, a página nova da operação em `docs/api/trips/` e o índice [`docs/api/README.md`](../../api/README.md) atualizados. É uma operação a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-12, quadro-resumo e matriz de rastreabilidade.

## Fora deste plano

- Encaixar os itens no roteiro respeitando as restrições (RF-13).
- Buscar horários de funcionamento em fontes externas.
