#!/usr/bin/env bash
# Reproduz os experimentos: reconstrói o corpus (URLs e commits fixos em repos.txt), roda os dois
# algoritmos nas mesmas configurações, grava experiments/results/*.csv e gera os gráficos.
#
# Requisitos: java 17+, git, acesso à Internet (apenas para clonar), python3 + matplotlib (gráficos).
set -euo pipefail
cd "$(dirname "$0")/.."

case "${LC_ALL:-${LANG:-}}" in
  *UTF-8*|*utf8*|*UTF8*) ;;
  *) export LC_ALL=C.UTF-8 ;;
esac

./build.sh >/dev/null
export BUSCA_HOME="${BUSCA_HOME:-$PWD/out/corpus-home}"
rm -rf "$BUSCA_HOME"

# repos.txt: <url> <commit completo>, uma linha por repositório
while read -r url commit; do
  [ -z "$url" ] && continue
  case "$url" in \#*) continue ;; esac
  ./busca add "$url" --commit "$commit"
done < experiments/repos.txt

mkdir -p experiments/results
java -Xmx2g -Dfile.encoding=UTF-8 -cp out/classes br.ufrpe.busca.experiment.Experiment \
  --home "$BUSCA_HOME" --out experiments/results

python3 experiments/plot.py experiments/results experiments/figures
