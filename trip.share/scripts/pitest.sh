#!/usr/bin/env bash
#
# Execução do PIT Mutation Testing no TripShare Backend.
#
# Uso:
#   ./scripts/pitest.sh tests    # testes unitários originais
#   ./scripts/pitest.sh pit      # análise de mutação + relatórios HTML/XML
#   ./scripts/pitest.sh report   # resumo Markdown a partir do mutations.xml
#   ./scripts/pitest.sh all      # testes, PIT e resumo
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_DIR"

REPORT_DIR="$PROJECT_DIR/target/pit-reports"
MUTATIONS_XML="$REPORT_DIR/mutations.xml"
SUMMARY_MD="$REPORT_DIR/summary.md"

log() { printf '\n==> %s\n' "$*"; }
die() { printf 'erro: %s\n' "$*" >&2; exit 1; }

run_tests() {
  log "Executando os testes unitários existentes"
  ./mvnw -B -ntp test
}

run_pit() {
  log "Executando PIT Mutation Testing (pode levar alguns minutos)"
  rm -rf "$REPORT_DIR"
  ./mvnw -B -ntp test-compile org.pitest:pitest-maven:mutationCoverage
  [ -f "$MUTATIONS_XML" ] || die "relatório XML não encontrado: $MUTATIONS_XML"
  log "Relatórios gerados em $REPORT_DIR"
}

run_report() {
  [ -f "$MUTATIONS_XML" ] || die "execute './scripts/pitest.sh pit' antes de gerar o resumo"
  log "Gerando resumo a partir de $MUTATIONS_XML"
  python3 "$SCRIPT_DIR/pitest_report.py" --xml "$MUTATIONS_XML" --output "$SUMMARY_MD"
}

case "${1:-}" in
  tests) run_tests ;;
  pit) run_pit ;;
  report) run_report ;;
  all)
    run_tests
    run_pit
    run_report
    ;;
  *)
    cat <<'USAGE'
Uso: ./scripts/pitest.sh <comando>

Comandos:
  tests    Executa os testes unitários existentes
  pit      Executa o PIT e gera target/pit-reports/mutations.xml e HTML
  report   Gera target/pit-reports/summary.md a partir do XML do PIT
  all      Executa testes, PIT e resumo
USAGE
    exit 1
    ;;
esac
