#!/bin/bash
# Trava do subagente revisor-requisitos.
# Roda antes de cada Read/Write do revisor e bloqueia (exit 2) qualquer arquivo
# que não seja docs/requirements/<task>/SPEC.md (leitura) ou
# docs/requirements/<task>/ENTENDIMENTO.md (escrita).

INPUT=$(cat)

TOOL=$(echo "$INPUT" | jq -er '.tool_name // ""') \
  || { echo "Bloqueado: não consegui ler a entrada do hook" >&2; exit 2; }
FILE=$(echo "$INPUT" | jq -er '.tool_input.file_path // ""') \
  || { echo "Bloqueado: não consegui ler a entrada do hook" >&2; exit 2; }

case "$TOOL" in
  Read)
    if [[ "$FILE" == */docs/requirements/*/SPEC.md ]]; then exit 0; fi
    echo "Bloqueado: o revisor só pode ler docs/requirements/<task>/SPEC.md (tentou: $FILE)" >&2
    exit 2
    ;;
  Write)
    if [[ "$FILE" == */docs/requirements/*/ENTENDIMENTO.md ]]; then exit 0; fi
    echo "Bloqueado: o revisor só pode escrever docs/requirements/<task>/ENTENDIMENTO.md (tentou: $FILE)" >&2
    exit 2
    ;;
esac

echo "Bloqueado: o revisor não pode usar a ferramenta $TOOL" >&2
exit 2
