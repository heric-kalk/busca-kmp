#!/usr/bin/env bash
# Compila e executa os testes automatizados (precisa de git; não usa rede).
set -euo pipefail
cd "$(dirname "$0")"

rm -rf out/test-classes
mkdir -p out/test-classes
javac -encoding UTF-8 -Xlint:all -d out/test-classes \
  $(find src/main/java src/test/java -name '*.java')
java -Dfile.encoding=UTF-8 -cp out/test-classes br.ufrpe.busca.testing.TestRunner "$@"
