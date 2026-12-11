#!/usr/bin/env bash
#
# Geração e execução de testes com Randoop para o TripShare Backend.
#
# Uso:
#   ./scripts/randoop.sh existing   # testes existentes + cobertura JaCoCo
#   ./scripts/randoop.sh generate   # baixa/configura o Randoop e gera os testes
#   ./scripts/randoop.sh randoop    # compila/executa os testes gerados + cobertura
#   ./scripts/randoop.sh union      # une as duas execuções JaCoCo
#   ./scripts/randoop.sh compare    # gera a tabela comparativa
#   ./scripts/randoop.sh all        # fluxo completo
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$PROJECT_DIR"

RANDOOP_VERSION="4.3.4"
JACOCO_VERSION="0.8.16"
JUNIT_VERSION="4.13.2"
HAMCREST_VERSION="1.3"

CACHE_DIR="${RANDOOP_CACHE_DIR:-$HOME/.cache/trip-share/randoop}"
RANDOOP_DIR="$CACHE_DIR/randoop-$RANDOOP_VERSION"
RANDOOP_JAR="$RANDOOP_DIR/randoop-all-$RANDOOP_VERSION.jar"

TARGET="$PROJECT_DIR/target/randoop"
GENERATED="$TARGET/generated"
LIB="$TARGET/lib"
CLASSES="$TARGET/classes"
CLASSLIST="$SCRIPT_DIR/randoop-classes.txt"

# Limites de geração. O Randoop para quando o primeiro limite é atingido.
GEN_TIME_LIMIT="${RANDOOP_TIME_LIMIT:-300}"
GEN_OUTPUT_LIMIT="${RANDOOP_OUTPUT_LIMIT:-500}"
GEN_SEED="${RANDOOP_SEED:-20261210}"

JUNIT_JAR="$LIB/junit-$JUNIT_VERSION.jar"
HAMCREST_JAR="$LIB/hamcrest-core-$HAMCREST_VERSION.jar"
JACOCO_CLI_JAR="$LIB/org.jacoco.cli-$JACOCO_VERSION-nodeps.jar"
JACOCO_AGENT_JAR="$LIB/org.jacoco.agent-$JACOCO_VERSION-runtime.jar"

log() { printf '\n==> %s\n' "$*"; }
die() { printf 'erro: %s\n' "$*" >&2; exit 1; }

require_file() {
  [ -f "$1" ] || die "arquivo não encontrado: $1"
}

classpath() {
  printf '%s' "target/classes:$(cat "$TARGET/runtime-classpath.txt"):$JUNIT_JAR:$HAMCREST_JAR"
}

ensure_randoop() {
  if [ -f "$RANDOOP_JAR" ]; then
    return
  fi
  command -v curl >/dev/null 2>&1 || die "curl é necessário para baixar o Randoop"
  command -v unzip >/dev/null 2>&1 || die "unzip é necessário para extrair o Randoop"
  mkdir -p "$CACHE_DIR"
  local zip="$CACHE_DIR/randoop-$RANDOOP_VERSION.zip"
  if [ ! -f "$zip" ]; then
    log "Baixando Randoop $RANDOOP_VERSION"
    curl -fL --max-time 300 -o "$zip" \
      "https://github.com/randoop/randoop/releases/download/v$RANDOOP_VERSION/randoop-$RANDOOP_VERSION.zip"
  fi
  log "Extraindo Randoop em $CACHE_DIR"
  unzip -q -o "$zip" -d "$CACHE_DIR"
  require_file "$RANDOOP_JAR"
}

copy_artifact() {
  local artifact="$1" destination="$2"
  if [ ! -f "$destination" ]; then
    ./mvnw -q -B -ntp dependency:copy \
      -Dartifact="$artifact" -DoutputDirectory="$LIB"
  fi
}

ensure_classpath() {
  [ -d target/classes ] || ./mvnw -q -B -ntp -DskipTests compile
  mkdir -p "$TARGET" "$LIB"
  if [ ! -f "$TARGET/runtime-classpath.txt" ]; then
    log "Montando classpath de produção"
    ./mvnw -q -B -ntp dependency:build-classpath \
      -Dmdep.outputFile="$TARGET/runtime-classpath.txt" -DincludeScope=runtime
  fi
  copy_artifact "junit:junit:$JUNIT_VERSION" "$JUNIT_JAR"
  copy_artifact "org.hamcrest:hamcrest-core:$HAMCREST_VERSION" "$HAMCREST_JAR"
  copy_artifact "org.jacoco:org.jacoco.cli:$JACOCO_VERSION:jar:nodeps" "$JACOCO_CLI_JAR"
  copy_artifact "org.jacoco:org.jacoco.agent:$JACOCO_VERSION:jar:runtime" "$JACOCO_AGENT_JAR"
}

count_surefire() {
  python3 - <<'PY'
import glob
import xml.etree.ElementTree as ET

tests = failures = errors = skipped = 0
for path in glob.glob("target/surefire-reports/TEST-*.xml"):
    root = ET.parse(path).getroot()
    tests += int(root.get("tests", 0))
    failures += int(root.get("failures", 0))
    errors += int(root.get("errors", 0))
    skipped += int(root.get("skipped", 0))
print(f"Testes existentes: {tests} executados, {failures} falhas, {errors} erros, {skipped} ignorados")
PY
}

run_existing() {
  log "Executando testes existentes com JaCoCo"
  ./mvnw -B -ntp clean test
  count_surefire
  require_file target/site/jacoco/jacoco.xml
}

generate() {
  ensure_randoop
  ensure_classpath
  require_file "$CLASSLIST"
  log "Gerando testes com Randoop (time-limit=${GEN_TIME_LIMIT}s, output-limit=$GEN_OUTPUT_LIMIT, seed=$GEN_SEED)"
  rm -rf "$GENERATED"
  mkdir -p "$GENERATED"
  java -Xmx2g -cp "$RANDOOP_JAR:$(classpath)" randoop.main.Main gentests \
    --classlist="$CLASSLIST" \
    --time-limit="$GEN_TIME_LIMIT" \
    --output-limit="$GEN_OUTPUT_LIMIT" \
    --maxsize=50 \
    --only-test-public-members=true \
    --junit-package-name=randoop.generated \
    --junit-output-dir="$GENERATED" \
    --randomseed="$GEN_SEED" \
    --omit-methods='.*\.from' \
    --check-compilable=true \
    | tee "$TARGET/randoop-generation.log"
  require_file "$GENERATED/randoop/generated/RegressionTest.java"
}

run_randoop() {
  ensure_classpath
  if [ ! -f "$GENERATED/randoop/generated/RegressionTest.java" ]; then
    log "Testes gerados não encontrados; executando a geração primeiro"
    generate
  fi
  require_file "$GENERATED/randoop/generated/RegressionTest.java"
  log "Compilando os testes gerados"
  rm -rf "$CLASSES"
  mkdir -p "$CLASSES"
  javac --release 17 -proc:none -cp "$(classpath)" -d "$CLASSES" \
    $(find "$GENERATED" -name '*.java')

  local cp
  cp="$CLASSES:$(classpath)"
  local agent_opts
  agent_opts="destfile=$TARGET/jacoco-randoop.exec,append=false,includes=ufcg.software.engineering.trip.share.*"
  rm -f "$TARGET/jacoco-randoop.exec"

  log "Executando RegressionTest"
  set +e
  java -javaagent:"$JACOCO_AGENT_JAR=$agent_opts" -cp "$cp" \
    org.junit.runner.JUnitCore randoop.generated.RegressionTest \
    | tee "$TARGET/randoop-regression.log"
  local regression_status=${PIPESTATUS[0]}
  set -e

  local error_status=0
  if [ -f "$GENERATED/randoop/generated/ErrorTest.java" ]; then
    log "Executando ErrorTest (falhas esperadas devem ser analisadas)"
    set +e
    java -javaagent:"$JACOCO_AGENT_JAR=${agent_opts/append=false/append=true}" -cp "$cp" \
      org.junit.runner.JUnitCore randoop.generated.ErrorTest \
      | tee "$TARGET/randoop-error.log"
    error_status=${PIPESTATUS[0]}
    set -e
  fi

  log "Gerando relatório JaCoCo dos testes do Randoop"
  mkdir -p target/site/jacoco-randoop
  java -jar "$JACOCO_CLI_JAR" report "$TARGET/jacoco-randoop.exec" \
    --classfiles target/classes --sourcefiles src/main/java \
    --html target/site/jacoco-randoop --xml target/site/jacoco-randoop/jacoco.xml
  require_file target/site/jacoco-randoop/jacoco.xml

  if [ "$regression_status" -ne 0 ]; then
    die "RegressionTest falhou (status $regression_status); veja $TARGET/randoop-regression.log"
  fi
  if [ "$error_status" -ne 0 ]; then
    printf '\nAviso: ErrorTest retornou status %s. As falhas estão em %s e devem ser analisadas.\n' \
      "$error_status" "$TARGET/randoop-error.log"
  fi
}

merge_union() {
  require_file target/jacoco.exec
  require_file "$TARGET/jacoco-randoop.exec"
  log "Unindo as execuções JaCoCo"
  rm -f "$TARGET/jacoco-union.exec"
  java -jar "$JACOCO_CLI_JAR" merge target/jacoco.exec "$TARGET/jacoco-randoop.exec" \
    --destfile "$TARGET/jacoco-union.exec"
  mkdir -p target/site/jacoco-union
  java -jar "$JACOCO_CLI_JAR" report "$TARGET/jacoco-union.exec" \
    --classfiles target/classes --sourcefiles src/main/java \
    --html target/site/jacoco-union --xml target/site/jacoco-union/jacoco.xml
  require_file target/site/jacoco-union/jacoco.xml
}

compare() {
  require_file target/site/jacoco/jacoco.xml
  require_file target/site/jacoco-randoop/jacoco.xml
  require_file target/site/jacoco-union/jacoco.xml
  log "Comparando cobertura"
  python3 "$SCRIPT_DIR/randoop_compare.py" \
    --existing target/site/jacoco/jacoco.xml \
    --randoop target/site/jacoco-randoop/jacoco.xml \
    --union target/site/jacoco-union/jacoco.xml \
    --classlist "$CLASSLIST" \
    --output "$TARGET/comparison.md"
}

case "${1:-}" in
  existing) run_existing ;;
  generate) generate ;;
  randoop) run_randoop ;;
  union) merge_union ;;
  compare) compare ;;
  all)
    run_existing
    generate
    run_randoop
    merge_union
    compare
    ;;
  *)
    cat <<'USAGE'
Uso: ./scripts/randoop.sh <comando>

Comandos:
  existing   Executa somente os testes existentes e coleta cobertura JaCoCo
  generate   Baixa o Randoop e gera os testes em target/randoop/generated
  randoop    Compila e executa os testes gerados, coletando cobertura
  union      Une as execuções dos testes existentes e do Randoop
  compare    Gera target/randoop/comparison.md com a tabela comparativa
  all        Executa o fluxo completo (existing, generate, randoop, union, compare)
USAGE
    exit 1
    ;;
esac
