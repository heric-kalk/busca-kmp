package br.ufrpe.busca.experiment;

import br.ufrpe.busca.algo.ComparisonCounter;
import br.ufrpe.busca.algo.IntList;
import br.ufrpe.busca.algo.KmpSearch;
import br.ufrpe.busca.algo.NaiveSearch;
import br.ufrpe.busca.algo.PreparedPattern;
import br.ufrpe.busca.algo.SearchAlgorithm;
import br.ufrpe.busca.corpus.BuscaException;
import br.ufrpe.busca.corpus.GitRunner;
import br.ufrpe.busca.corpus.RepoFiles;
import br.ufrpe.busca.corpus.RepoStore;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Experimentos reprodutíveis: compara KMP e busca ingênua EXCLUSIVAMENTE pelo número de comparações
 * entre caracteres (sem medir tempo), sobre os mesmos arquivos e padrões, e confere que ambos produzem
 * exatamente o mesmo conjunto de ocorrências em cada arquivo.
 *
 * <p>Uso: {@code java -cp out/classes br.ufrpe.busca.experiment.Experiment --home DIR --out DIR}
 */
public final class Experiment {

    private static final long SEED = 42L;
    private static final int[] LENGTHS = {2, 4, 8, 16, 32, 64};
    private static final int[] RARE_LENGTHS = {8, 16, 32, 64};
    private static final double[] FRACTIONS = {1.0 / 16, 1.0 / 8, 1.0 / 4, 1.0 / 2, 1.0};
    /** Caractere de uso privado: não aparece em código-fonte real (e é verificado em tempo de execução). */
    private static final int ABSENT_CHAR = 0xE000;
    private static final int FIXED_M = 16;
    private static final String[] HANDPICKED = {
            "import os", "return ", "def ", "TODO", "function ", "public static void main",
            "ação", "xyzzy-nao-existe-123"};

    record CorpusFile(int repoIdx, String repoId, String path, int[] text) {
    }

    record Pat(String family, int[] cps) {
        int m() {
            return cps.length;
        }
    }

    private final List<CorpusFile> all = new ArrayList<>();
    private PrintWriter results;
    private int configs;

    public static void main(String[] args) throws IOException {
        Path home = null;
        Path out = Paths.get("experiments/results");
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--home" -> home = Paths.get(args[++i]);
                case "--out" -> out = Paths.get(args[++i]);
                default -> throw new BuscaException("argumento desconhecido: " + args[i]);
            }
        }
        if (home == null) {
            throw new BuscaException("uso: Experiment --home DIR_DE_DADOS [--out DIR_DE_SAIDA]");
        }
        new Experiment().run(home, out);
    }

    private void run(Path home, Path out) throws IOException {
        GitRunner git = new GitRunner();
        RepoStore store = new RepoStore(home, git);
        List<RepoStore.Entry> repos = store.list();
        if (repos.size() < 3) {
            throw new BuscaException("são necessários pelo menos 3 repositórios cadastrados (há " + repos.size() + ")");
        }
        Files.createDirectories(out);

        // ---- carga do corpus (uma vez; todos os experimentos usam os mesmos arquivos) ----
        List<String> corpusRows = new ArrayList<>();
        long totalFiles = 0;
        long totalIgnored = 0;
        long totalChars = 0;
        for (int r = 0; r < repos.size(); r++) {
            RepoStore.Entry e = repos.get(r);
            long files = 0;
            long ignored = 0;
            long chars = 0;
            for (String rel : RepoFiles.listVersioned(git, store.localPath(e))) {
                RepoFiles.Loaded l = RepoFiles.load(store.localPath(e), rel);
                if (l.isIgnored()) {
                    ignored++;
                } else {
                    all.add(new CorpusFile(r, e.id(), rel, l.text()));
                    files++;
                    chars += l.text().length;
                }
            }
            corpusRows.add(csv(e.id(), e.url(), e.commit(), files, ignored, chars));
            totalFiles += files;
            totalIgnored += ignored;
            totalChars += chars;
        }
        corpusRows.add(csv("TOTAL", "", "", totalFiles, totalIgnored, totalChars));
        write(out.resolve("corpus.csv"), "repo,url,commit,files_searched,files_ignored,chars", corpusRows);

        // ---- padrões derivados do corpus ----
        Map<String, Integer> lineCounts = countLines();
        int[] freqLine = pickFrequentLine(lineCounts);
        int[] rareLine = pickRareLine(lineCounts);

        results = new PrintWriter(Files.newBufferedWriter(out.resolve("results.csv"), StandardCharsets.UTF_8));
        results.println("series,label,corpus_files,corpus_chars,family,m,pattern,occurrences,algorithm,"
                + "preprocessing_comparisons,search_comparisons,total_comparisons,same_occurrence_set");
        try {
            // Série m: corpus completo, comprimento do padrão variando.
            for (int m : LENGTHS) {
                runConfig("m", "full", all, new Pat("freq", Arrays.copyOf(freqLine, m)));
                if (contains(RARE_LENGTHS, m)) {
                    runConfig("m", "full", all, new Pat("rare", Arrays.copyOf(rareLine, m)));
                }
                runConfig("m", "full", all, absent(freqLine, m));
                runConfig("m", "full", all, spaces(m));
                runConfig("m", "full", all, spacesAbsent(m));
            }
            // Série N: padrão fixo (m = 16), corpus crescente (subconjuntos de arquivos, ordem embaralhada com semente fixa).
            List<CorpusFile> shuffled = new ArrayList<>(all);
            Collections.shuffle(shuffled, new Random(SEED));
            Pat[] fixed = {
                    new Pat("freq", Arrays.copyOf(freqLine, FIXED_M)),
                    new Pat("rare", Arrays.copyOf(rareLine, FIXED_M)),
                    absent(freqLine, FIXED_M),
                    spacesAbsent(FIXED_M)};
            for (double f : FRACTIONS) {
                int k = Math.max(1, (int) Math.round(f * shuffled.size()));
                List<CorpusFile> subset = shuffled.subList(0, k);
                for (Pat p : fixed) {
                    runConfig("N", "frac=" + f, subset, p);
                }
            }
            // Série repos: cada repositório isoladamente (combinações distintas dos arquivos reais).
            for (int r = 0; r < repos.size(); r++) {
                final int idx = r;
                List<CorpusFile> only = all.stream().filter(c -> c.repoIdx() == idx).toList();
                for (Pat p : fixed) {
                    runConfig("repo", repos.get(r).id(), only, p);
                }
            }
            // Padrões "reais" escolhidos à mão, corpus completo.
            for (String h : HANDPICKED) {
                runConfig("handpicked", "full", all, new Pat("handpicked", h.codePoints().toArray()));
            }
        } finally {
            results.close();
        }

        List<String> env = new ArrayList<>();
        env.add("java=" + System.getProperty("java.version"));
        env.add("os=" + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        env.add("seed=" + SEED);
        env.add("configuracoes=" + configs);
        env.add("linha_frequente(64)=" + display(Arrays.copyOf(freqLine, 64)) + "  [ocorrências da linha inteira: "
                + lineCounts.get(new String(freqLine, 0, freqLine.length)) + "]");
        env.add("linha_rara(64)=" + display(Arrays.copyOf(rareLine, 64)));
        env.add("caractere_ausente=U+" + Integer.toHexString(ABSENT_CHAR).toUpperCase());
        Files.write(out.resolve("environment.txt"), env, StandardCharsets.UTF_8);
        System.out.println("ok: " + configs + " configurações; resultados em " + out);
    }

    // ---------- derivação dos padrões ----------

    private Map<String, Integer> countLines() {
        Map<String, Integer> counts = new HashMap<>();
        for (CorpusFile f : all) {
            int start = 0;
            int[] t = f.text();
            for (int i = 0; i <= t.length; i++) {
                if (i == t.length || t[i] == '\n') {
                    int end = i;
                    if (end > start && t[end - 1] == '\r') {
                        end--;
                    }
                    counts.merge(new String(t, start, end - start), 1, Integer::sum);
                    start = i + 1;
                }
            }
        }
        return counts;
    }

    private static boolean looksLikeText(String line) {
        long alnum = line.codePoints().filter(Character::isLetterOrDigit).count();
        return alnum >= 20;
    }

    /** Linha mais repetida (>= 64 caracteres, com texto de verdade); empate: menor lexicograficamente. */
    private static int[] pickFrequentLine(Map<String, Integer> counts) {
        String best = null;
        int bestCount = 0;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            String line = e.getKey();
            if (line.codePointCount(0, line.length()) < 64 || !looksLikeText(line)) {
                continue;
            }
            int c = e.getValue();
            if (c > bestCount || (c == bestCount && line.compareTo(best) < 0)) {
                best = line;
                bestCount = c;
            }
        }
        if (best == null) {
            throw new BuscaException("corpus sem linhas longas repetidas para derivar os padrões frequentes");
        }
        return best.codePoints().toArray();
    }

    /** Primeira linha (em ordem do corpus) única, com >= 80 caracteres após remover indentação. */
    private int[] pickRareLine(Map<String, Integer> counts) {
        for (CorpusFile f : all) {
            int[] t = f.text();
            int start = 0;
            for (int i = 0; i <= t.length; i++) {
                if (i == t.length || t[i] == '\n') {
                    String line = new String(t, start, i - start);
                    start = i + 1;
                    if (line.endsWith("\r")) {
                        line = line.substring(0, line.length() - 1);
                    }
                    String trimmed = line.stripLeading();
                    if (counts.get(line) == 1 && trimmed.codePointCount(0, trimmed.length()) >= 80
                            && looksLikeText(trimmed)) {
                        return trimmed.codePoints().toArray();
                    }
                }
            }
        }
        throw new BuscaException("corpus sem linha única longa para derivar os padrões raros");
    }

    private static Pat absent(int[] freqLine, int m) {
        int[] p = Arrays.copyOf(freqLine, m);
        p[m - 1] = ABSENT_CHAR;
        return new Pat("absent", p);
    }

    /** m espaços: ocorrências sobrepostas em toda indentação (padrão periódico, casa em corridas longas). */
    private static Pat spaces(int m) {
        int[] p = new int[m];
        Arrays.fill(p, ' ');
        return new Pat("spaces", p);
    }

    /** m-1 espaços + caractere ausente: casamentos parciais longos em cada indentação, nunca casa por inteiro. */
    private static Pat spacesAbsent(int m) {
        int[] p = new int[m];
        Arrays.fill(p, ' ');
        p[m - 1] = ABSENT_CHAR;
        return new Pat("spaces_absent", p);
    }

    private static boolean contains(int[] arr, int v) {
        for (int x : arr) {
            if (x == v) {
                return true;
            }
        }
        return false;
    }

    // ---------- execução de uma configuração ----------

    private void runConfig(String series, String label, List<CorpusFile> files, Pat pat) {
        configs++;
        long chars = 0;
        for (CorpusFile f : files) {
            chars += f.text().length;
        }
        SearchAlgorithm[] algos = {new NaiveSearch(), new KmpSearch()};
        int[][][] hits = new int[2][][];
        long[] z = new long[2];
        ComparisonCounter[] counters = new ComparisonCounter[2];
        for (int a = 0; a < 2; a++) {
            counters[a] = new ComparisonCounter();
            PreparedPattern prepared = algos[a].prepare(pat.cps(), counters[a]); // uma vez por configuração
            hits[a] = new int[files.size()][];
            for (int i = 0; i < files.size(); i++) {
                IntList l = new IntList();
                prepared.search(files.get(i).text(), l);
                hits[a][i] = l.toArray();
                z[a] += l.size();
            }
        }
        boolean same = z[0] == z[1];
        for (int i = 0; same && i < files.size(); i++) {
            same = Arrays.equals(hits[0][i], hits[1][i]);
        }
        if (!same) {
            throw new IllegalStateException("KMP e ingênuo divergem para o padrão " + display(pat.cps()));
        }
        if (pat.family().endsWith("absent") && z[0] != 0) {
            throw new IllegalStateException("padrão 'ausente' ocorre no corpus: " + display(pat.cps()));
        }
        for (int a = 0; a < 2; a++) {
            results.println(csv(series, label, files.size(), chars, pat.family(), pat.m(), display(pat.cps()), z[a],
                    algos[a].name(), counters[a].preprocessing(), counters[a].search(), counters[a].total(), same));
        }
    }

    // ---------- utilidades ----------

    /** Representação legível: ASCII imprimível como está; o restante como \\u{hex}. */
    static String display(int[] cps) {
        StringBuilder sb = new StringBuilder();
        for (int c : cps) {
            if (c == '\t') {
                sb.append("\\t");
            } else if (c >= 32 && c < 127) {
                sb.append((char) c);
            } else {
                sb.append("\\u{").append(Integer.toHexString(c)).append('}');
            }
        }
        return sb.toString();
    }

    private static String csv(Object... fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            String s = String.valueOf(fields[i]);
            if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
                s = "\"" + s.replace("\"", "\"\"") + "\"";
            }
            sb.append(s);
        }
        return sb.toString();
    }

    private static void write(Path file, String header, List<String> rows) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(header);
        lines.addAll(rows);
        Files.write(file, lines, StandardCharsets.UTF_8);
    }
}
