#!/usr/bin/env bash
# Диагностика запущенного приложения через jcmd.
# Пример: perf/diagnostics.sh before          (метка папки с результатами)
#         perf/diagnostics.sh before 60       (+ запись JFR на 60 секунд)
set -euo pipefail

LABEL="${1:-run}"
JFR_SECONDS="${2:-0}"
DIR="$(cd "$(dirname "$0")" && pwd)"
OUT="$DIR/results/diagnostics/$LABEL"

PID="$(jcmd | awk '/ReviewParserApplication/ {print $1; exit}')"
if [ -z "$PID" ]; then
  echo "Приложение не запущено: ./mvnw spring-boot:run -Dspring-boot.run.profiles=perf" >&2
  exit 1
fi
mkdir -p "$OUT"
echo "PID приложения: $PID, результаты: $OUT"

# Флаги JVM и состояние кучи
jcmd "$PID" VM.flags > "$OUT/vm-flags.txt"
jcmd "$PID" GC.heap_info > "$OUT/heap-info.txt"
# Thread dump: три снимка с интервалом, чтобы увидеть, где потоки стоят постоянно
for i in 1 2 3; do
  jcmd "$PID" Thread.print -l > "$OUT/threads-$i.txt"
  sleep 2
done
# Какие классы занимают больше всего памяти (живые объекты, перед подсчётом — полная сборка)
jcmd "$PID" GC.class_histogram > "$OUT/class-histogram.txt"
# Heap dump для VisualVM / Eclipse MAT
jcmd "$PID" GC.heap_dump "$OUT/heap.hprof" > /dev/null

if [ "$JFR_SECONDS" -gt 0 ]; then
  # Java Flight Recorder: горячие методы, аллокации, паузы GC, блокировки
  jcmd "$PID" JFR.start name=perf duration="${JFR_SECONDS}s" settings=profile filename="$OUT/recording.jfr" > /dev/null
  echo "JFR пишется $JFR_SECONDS с в $OUT/recording.jfr"
fi
echo "Готово"
