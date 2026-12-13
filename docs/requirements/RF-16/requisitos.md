# Plano de implementação — RF-16: preferências de viagem

**Estado:** proposta, aguardando as decisões abaixo. Nada deste plano foi implementado.
**Data:** 12 de dezembro de 2026. **Base analisada:** `development` em `bb5bba4`.

[Requisito oficial](../../especificacao-do-projeto.md#rf-16--definir-preferências-de-viagem)

## Objetivo

Permitir que o usuário escolha, por viagem, os interesses que filtram o Feed Explorar. O feed já aplica os interesses salvos, mas nenhuma rota permite salvá-los.

Nenhuma migration é necessária. A V2 já criou `trip_interests` e preencheu `interests` com as sete opções. Este plano não depende de outros RFs e pode ser implementado em paralelo.

## Decisões necessárias

A recomendação é uma proposta, não uma regra aprovada. O restante do plano supõe que ela foi aceita.

| ID | Decisão | Recomendação | Se for diferente |
| --- | --- | --- | --- |
| D16-1 | Com preferências salvas, o feed pode mostrar tudo? | Sim, com um parâmetro opcional `useInterests=false` em `GET /trips/{id}/explore`. O RF diz que o feed "pode ser filtrado"; hoje o filtro é sempre aplicado. | Para ver tudo, o usuário teria de apagar as preferências. |
| D16-2 | `POST /trips` também recebe as preferências? | Não. Ao cadastrar a viagem, o frontend cria a viagem e depois salva as preferências. Se a segunda chamada falhar, a viagem continua válida. | Uma única chamada exige mudar o contrato de criação. |

## Contrato

**`GET /interests`** — lista as opções disponíveis, em ordem alfabética do rótulo.

```json
[{"code": "CAFES", "label": "Cafés"}, {"code": "MUSEUMS", "label": "Museus"}]
```

**`GET /trips/{id}/interests`** — devolve os interesses da viagem, no mesmo formato. Sem preferências, `200` com `[]`.

**`PUT /trips/{id}/interests`** — substitui toda a seleção e devolve o resultado. Lista vazia remove as preferências.

```json
{"interests": ["MUSEUMS", "CAFES"]}
```

| Código | Rótulo |
| --- | --- |
| `BEACHES` | Praias |
| `TRAILS` | Trilhas |
| `RESTAURANTS` | Restaurantes |
| `CAFES` | Cafés |
| `MUSEUMS` | Museus |
| `LANDMARKS` | Pontos turísticos |
| `WINERIES` | Vinícolas |

| Situação | Resposta |
| --- | --- |
| Campo `interests` ausente ou `null`, ou código desconhecido | `400`; a seleção anterior é mantida |
| Código repetido na lista | Aceito e gravado uma vez |
| Viagem de outro usuário | `403` |
| Viagem inexistente | `404` |

## Tarefas

1. Criar `InterestRepository` e o DTO com código e rótulo.
2. Criar em `Trip` o método que substitui os interesses.
3. Criar o serviço e o controller das três rotas. A escrita usa `ownedTripForUpdate`.
4. Adicionar `useInterests` a `ExploreController` e `ExploreService`, com padrão `true`, para manter o comportamento atual.
5. Adicionar um teste que salve preferências pela API e confirme o filtro no feed.

## Critérios de aceite

- [ ] Salvar, trocar e remover preferências funciona, e a consulta reflete cada mudança.
- [ ] Código desconhecido retorna `400` e mantém a seleção anterior.
- [ ] Viagem sem preferências continua com o feed completo.
- [ ] Com preferências, o feed é filtrado; com `useInterests=false`, mostra tudo.
- [ ] Mudar preferências não altera roteiro, carrinho nem a `revision`.
- [ ] Usuário sem acesso à viagem recebe `403`.

## Atenção

O feed só funciona em viagens com destino. Sem o RF-04, um usuário novo salva as preferências, mas ainda não consegue ver o efeito delas.

## Conclusão

1. Testes unitários e com PostgreSQL passando, com Java 17:

   ```bash
   cd trip.share
   ./mvnw test
   ./mvnw -Pdatabase-it verify
   ```

2. `docs/openapi.yaml`, as páginas novas das três operações, [`explore-trip.md`](../../api/trips/explore-trip.md) e o índice [`docs/api/README.md`](../../api/README.md) atualizados. São três operações a mais no índice.
3. Na [especificação](../../especificacao-do-projeto.md): situação do RF-16, quadro-resumo e matriz de rastreabilidade.

## Fora deste plano

- Criar ou editar a lista de interesses.
- Usar os interesses na geração do roteiro (RF-11).
