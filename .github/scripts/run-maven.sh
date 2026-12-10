#!/usr/bin/env bash
set -euo pipefail

log=$(mktemp)
trap 'rm -f "$log"' EXIT

for attempt in 1 2 3; do
    extra_args=()
    if (( attempt > 1 )); then
        extra_args=(-U)
    fi

    status=0
    ./mvnw -B -ntp "${extra_args[@]}" "$@" 2>&1 | tee "$log" || status=${PIPESTATUS[0]}
    if (( status == 0 )); then
        exit 0
    fi

    if (( attempt == 3 )) || ! grep -Eq 'Could not transfer artifact.*from/to central .*HTTP Status: 429' "$log"; then
        exit "$status"
    fi

    delay=$((30 * attempt))
    echo "Maven Central returned HTTP 429. Retrying in ${delay}s."
    sleep "$delay"
done
