#!/usr/bin/env bash
# Збирання та запуск без зовнішніх залежностей (потрібен лише JDK 8–15).
#   ./run.sh demo [файл.json] — демонстрація роботи класів (за замовчуванням);
#                              якщо задано файл, ланцюг експортується в JSON
#   ./run.sh test   — запуск тестів
set -euo pipefail
cd "$(dirname "$0")"

rm -rf out
mkdir -p out/main out/test
javac -encoding UTF-8 -d out/main $(find src/main/java -name '*.java')
cp -R src/main/resources/. out/main/

case "${1:-demo}" in
  demo)
    java -Dfile.encoding=UTF-8 -cp out/main lab2.Main "${@:2}"
    ;;
  test)
    javac -encoding UTF-8 -cp out/main -d out/test $(find src/test/java -name '*.java')
    cp -R src/test/resources/. out/test/
    java -Dfile.encoding=UTF-8 -cp out/main:out/test lab2.TestRunner
    ;;
  *)
    echo "Використання: $0 [demo|test]" >&2
    exit 2
    ;;
esac
