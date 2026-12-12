# Limpar as atividades de um dia

`DELETE /trips/{id}/days/{dayId}/activities?confirm=true&revision=0` · `operationId: clearTripDay` · RF-13

Exige ID token Firebase, perfil ativo e propriedade da viagem. `id` e `dayId` são UUIDs. Envie `confirm=true` e a revisão atual obtida na consulta. O sucesso retorna `204` sem corpo. A operação remove as atividades do dia em uma transação e preserva o dia, seus horários e os itens do carrinho.

Confirmação ausente ou inválida e parâmetros malformados geram `400`. Falha de autenticação gera `401`, falta de permissão gera `403`, e dia ausente ou de outra viagem, viagem ou perfil inexistente gera `404`. Uma revisão desatualizada gera `409` e preserva os dados. Consulte novamente o roteiro para obter a nova revisão. Veja as [convenções](../conventions.md) para erros compartilhados.
