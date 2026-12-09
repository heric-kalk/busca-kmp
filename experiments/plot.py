#!/usr/bin/env python3
"""Gera os gráficos do relatório a partir de results.csv.

Uso: python3 experiments/plot.py experiments/results experiments/figures
Requer matplotlib. Cores validadas (azul/laranja, ΔE CVD > 26); a identidade do algoritmo também é
codificada por marcador e traço, não só por cor.
"""
import csv
import sys
from collections import defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

KMP_COLOR = "#257de0"
NAIVE_COLOR = "#f47230"
INK = "#191919"
INK2 = "#666666"
GRID = "#e6e6e6"

FAMILY_TITLES = {
    "freq": "frequente\n(prefixo de linha repetida)",
    "rare": "raro\n(prefixo de linha única)",
    "absent": "ausente\n(prefixo frequente + U+E000)",
    "spaces": "m espaços\n(indentação)",
    "spaces_absent": "(m−1) espaços + U+E000\n(ausente)",
}


def load(results_dir):
    with open(Path(results_dir) / "results.csv", encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    for r in rows:
        for k in ("corpus_files", "corpus_chars", "m", "occurrences", "preprocessing_comparisons",
                  "search_comparisons", "total_comparisons"):
            r[k] = int(r[k])
    return rows


def pair(rows, series, family, xkey, label_filter=None):
    """Devolve [(x, naive_total, kmp_total, kmp_search, kmp_pre)] ordenado por x."""
    by = defaultdict(dict)
    for r in rows:
        if r["series"] != series or r["family"] != family:
            continue
        if label_filter and not label_filter(r):
            continue
        by[r[xkey]][r["algorithm"]] = r
    out = []
    for x in sorted(by):
        n, k = by[x]["naive"], by[x]["kmp"]
        out.append((x, n["total_comparisons"], k["total_comparisons"]))
    return out


def style(ax):
    ax.grid(True, color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)
    for s in ("top", "right"):
        ax.spines[s].set_visible(False)
    for s in ("left", "bottom"):
        ax.spines[s].set_color("#bbbbbb")
    ax.tick_params(colors=INK2, labelsize=8)


def figure(rows, series, families, xkey, xlabel, xscale, xfmt, fname, title, filt=None):
    n = len(families)
    fig, axes = plt.subplots(2, n, figsize=(3.3 * n, 6.4), sharex="col",
                             gridspec_kw={"height_ratios": [3, 2]})
    for j, fam in enumerate(families):
        data = pair(rows, series, fam, xkey, filt)
        xs = [xfmt(d[0]) for d in data]
        naive = [d[1] / 1e6 for d in data]
        kmp = [d[2] / 1e6 for d in data]
        ratio = [d[1] / d[2] for d in data]
        ax = axes[0][j]
        style(ax)
        ax.plot(xs, naive, color=NAIVE_COLOR, marker="s", markersize=5, linewidth=2, linestyle="--",
                label="Ingênuo")
        ax.plot(xs, kmp, color=KMP_COLOR, marker="o", markersize=5, linewidth=2, label="KMP (pré + busca)")
        if xscale == "log2":
            ax.set_xscale("log", base=2)
        ax.set_title(FAMILY_TITLES[fam], fontsize=9, color=INK)
        if j == 0:
            ax.set_ylabel("comparações de caracteres (milhões)", fontsize=9, color=INK2)
        ymax = max(naive + kmp)
        ymin = min(naive + kmp)
        # rótulos diretos nos últimos pontos
        ax.annotate(f"{naive[-1]:.2f}", (xs[-1], naive[-1]), textcoords="offset points",
                    xytext=(0, 8 if naive[-1] >= kmp[-1] else -14), ha="center", fontsize=8, color=INK)
        ax.annotate(f"{kmp[-1]:.2f}", (xs[-1], kmp[-1]), textcoords="offset points",
                    xytext=(0, -14 if naive[-1] >= kmp[-1] else 8), ha="center", fontsize=8, color=INK)
        ax.set_ylim(0 if series == "N" else max(0, ymin * 0.9), ymax * 1.12)
        bx = axes[1][j]
        style(bx)
        bx.axhline(1.0, color="#999999", linewidth=1)
        bx.plot(xs, ratio, color=INK, marker="D", markersize=4, linewidth=1.6)
        if xscale == "log2":
            bx.set_xscale("log", base=2)
        bx.set_xlabel(xlabel, fontsize=9, color=INK2)
        if j == 0:
            bx.set_ylabel("razão ingênuo / KMP", fontsize=9, color=INK2)
        lo, hi = min(ratio + [1.0]), max(ratio + [1.0])
        pad = max((hi - lo) * 0.25, 0.004)
        bx.set_ylim(lo - pad, hi + pad)
        if xscale == "log2":
            bx.set_xticks(xs)
            bx.set_xticklabels([str(int(x)) for x in xs])
    h, l = axes[0][0].get_legend_handles_labels()
    fig.legend(h, l, loc="upper center", ncol=2, frameon=False, fontsize=10, bbox_to_anchor=(0.5, 0.955))
    fig.suptitle(title, fontsize=12, color=INK, y=0.995)
    fig.tight_layout(rect=(0, 0, 1, 0.92))
    fig.savefig(fname, dpi=160, facecolor="white")
    plt.close(fig)


def main():
    results_dir = sys.argv[1] if len(sys.argv) > 1 else "experiments/results"
    out_dir = Path(sys.argv[2] if len(sys.argv) > 2 else "experiments/figures")
    out_dir.mkdir(parents=True, exist_ok=True)
    rows = load(results_dir)

    figure(rows, "m", ["freq", "rare", "absent", "spaces", "spaces_absent"], "m",
           "comprimento do padrão m", "log2", lambda v: v, out_dir / "fig_comparacoes_vs_m.png",
           "Comparações em função do comprimento do padrão (corpus completo, N = 6,13 milhões de caracteres)")

    figure(rows, "N", ["freq", "rare", "absent", "spaces_absent"], "corpus_chars",
           "tamanho do corpus N (milhões de caracteres)", "linear", lambda v: v / 1e6,
           out_dir / "fig_comparacoes_vs_N.png",
           "Comparações em função do tamanho do corpus (m = 16; subconjuntos de arquivos dos 4 repositórios)")
    print("ok:", ", ".join(sorted(p.name for p in out_dir.glob("*.png"))))


if __name__ == "__main__":
    main()
