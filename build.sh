#!/usr/bin/env bash
# Compila o projeto com javac (sem dependências externas) e gera out/busca.jar.
set -euo pipefail
cd "$(dirname "$0")"

rm -rf out/classes
mkdir -p out/classes
javac -encoding UTF-8 -Xlint:all -d out/classes $(find src/main/java -name '*.java')
jar --create --file out/busca.jar --main-class br.ufrpe.busca.cli.Main -C out/classes .
echo "ok: out/busca.jar"
