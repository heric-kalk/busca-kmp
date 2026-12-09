# Motor de busca em código-fonte de múltiplos repositórios (KMP vs. busca ingênua)

Atividade prática de Algoritmos e Estruturas de Dados (UFRPE). Busca literal, com distinção de
maiúsculas e minúsculas, em cópias locais de repositórios públicos do GitHub, com dois algoritmos
intercambiáveis (busca ingênua e Knuth–Morris–Pratt) instrumentados para contar comparações entre
caracteres.

## Requisitos

- Java 17 ou superior (testado com Java 21): `java` e `javac`
- `git`
- Internet apenas para `add` (clonagem); `search` funciona offline
- Python 3 com `matplotlib` apenas para regerar os gráficos (`pip install matplotlib`)

Não há dependências externas de Java: o projeto compila com `javac` e os testes usam um executor
mínimo próprio.

## Instalação e uso

```bash
./build.sh                                   # compila e gera out/busca.jar
./busca add https://github.com/pallets/flask
./busca add https://github.com/psf/requests
./busca list
./busca search "import os" --algorithm kmp
./busca search "import os" --algorithm naive
```

Comandos:

| Comando | Efeito |
| --- | --- |
| `busca add URL [--commit SHA40]` | clona (raso) um repositório público do GitHub e o cadastra; com `--commit`, obtém exatamente aquele commit |
| `busca list` | lista os repositórios cadastrados (id, commit, URL) |
| `busca search PADRÃO [--algorithm kmp\|naive] [--summary-only]` | busca todas as ocorrências (inclusive sobrepostas) em todo o corpus local |

Opções globais: `--home DIR` define o diretório de dados (padrão: `$BUSCA_HOME` ou `~/.busca`). Use `--`
antes de um padrão que comece com `-`.

Os dados persistem entre execuções (`registry.tsv` e `repos/proprietario_nome/`). Uma busca não clona
de novo nem usa a Internet.

### Saída

```
pallets/flask:docs/patterns/favicon.rst:36:5:      import os
...
Total arquivo pallets/flask:docs/patterns/favicon.rst: 1
Total repositório pallets/flask: 22
Total geral: 30
Arquivos pesquisados: 888 (6129493 caracteres)
Arquivos ignorados: 14 (não regulares/links simbólicos: 2, binários: 12, UTF-8 inválido: 0, erro de leitura: 0)
Algoritmo: kmp | comprimento do padrão: 9
Comparações de caracteres: pré-processamento=8, busca=6330085, total=6330093
```

Linha e coluna começam em 1 e contam caracteres Unicode (pontos de código). O padrão é literal, não vazio
e sem quebras de linha. Arquivos ignorados: não regulares (links simbólicos, submódulos), binários
(contêm o byte 0) e UTF-8 inválido.

## Testes

```bash
./test.sh
```

40 testes com resultados esperados explícitos: tabela do enunciado (texto vazio, padrão vazio,
sobreposição, prefixos/sufixos repetidos, caixa, acentos, vários arquivos e repositórios), contagem
exata de comparações, equivalência com um oráculo em textos aleatórios, seleção de arquivos em um
repositório Git local, e cadastro (falha de clonagem sem alterar o cadastro, duplicatas). Não usam a rede.

## Experimentos

```bash
experiments/run_experiments.sh
```

Reconstrói o corpus a partir de `experiments/repos.txt` (URL e commit de cada repositório), roda os dois
algoritmos nas mesmas configurações (72 configurações), verifica que produzem exatamente as mesmas
ocorrências, grava `experiments/results/*.csv` e gera `experiments/figures/*.png`. A comparação usa
apenas contagem de comparações de caracteres, sem medir tempo.

Resultados atuais: `experiments/results/corpus.csv` (corpus: 4 repositórios, 888 arquivos, 6.129.493
caracteres) e `experiments/results/results.csv` (144 linhas). O relatório técnico descreve a solução, a
análise de complexidade, a metodologia, os resultados e a discussão.

## Relatório técnico

`relatorio_tecnico.pdf`: descrição da solução, análise de complexidade (tempo e memória, pior caso, efeito
do reaproveitamento da tabela de prefixos, custos fora do núcleo), metodologia, resultados e discussão.

## Estrutura

```
src/main/java/br/ufrpe/busca/
  algo/        SearchAlgorithm, PreparedPattern, NaiveSearch, KmpSearch, ComparisonCounter
  corpus/      RepoRef, GitRunner, RepoStore, RepoFiles, LineIndex
  engine/      SearchEngine, SearchSummary, Occurrence
  cli/         Main
  experiment/  Experiment
src/test/java/ testes e executor de testes
experiments/   repos.txt, run_experiments.sh, plot.py, results/, figures/
```
