#!/usr/bin/env bash
# Нагрузочный тест /answer без GUI с HTML-отчётом.
# Пример: perf/run-jmeter.sh before 20 60   (метка, пользователей, секунд)
set -euo pipefail

LABEL="${1:-run}"
THREADS="${2:-20}"
DURATION="${3:-60}"
DIR="$(cd "$(dirname "$0")" && pwd)"
OUT="$DIR/results/jmeter/$LABEL-${THREADS}users"

rm -rf "$OUT"
mkdir -p "$OUT"
cd "$DIR/jmeter"
jmeter -n -t answer-load.jmx \
  -Jthreads="$THREADS" -Jduration="$DURATION" \
  -l "$OUT/results.jtl" -j "$OUT/jmeter.log" \
  -e -o "$OUT/report"
echo "HTML-отчёт: $OUT/report/index.html"
