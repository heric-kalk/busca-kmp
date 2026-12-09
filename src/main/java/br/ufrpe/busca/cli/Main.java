package br.ufrpe.busca.cli;

import br.ufrpe.busca.algo.KmpSearch;
import br.ufrpe.busca.algo.NaiveSearch;
import br.ufrpe.busca.algo.SearchAlgorithm;
import br.ufrpe.busca.corpus.BuscaException;
import br.ufrpe.busca.corpus.GitRunner;
import br.ufrpe.busca.corpus.IgnoreReason;
import br.ufrpe.busca.corpus.RepoStore;
import br.ufrpe.busca.engine.SearchEngine;
import br.ufrpe.busca.engine.SearchSummary;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.io.BufferedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Interface de linha de comando: add, list, search. */
public final class Main {

    private static final String USAGE = """
            Uso:
              busca [--home DIR] add URL [--commit SHA40]   cadastra e clona (raso) um repositório público do GitHub
              busca [--home DIR] list                       lista os repositórios cadastrados
              busca [--home DIR] search PADRÃO [--algorithm kmp|naive] [--summary-only]
                                                            busca literal em todo o corpus local (sem rede)

            O diretório de dados (--home) vale, por padrão, $BUSCA_HOME ou ~/.busca.
            Use "--" antes do padrão se ele começar com "-".
            """;

    public static void main(String[] args) {
        PrintStream out = new PrintStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), 1 << 16),
                false, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);
        int code;
        try {
            code = run(args, out, err);
        } finally {
            out.flush();
        }
        System.exit(code);
    }

    /** Executa um comando e devolve o código de saída (0 ok, 1 falha, 2 uso incorreto). */
    static int run(String[] args, PrintStream out, PrintStream err) {
        List<String> rest = new ArrayList<>();
        Path home = defaultHome();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--home")) {
                if (i + 1 >= args.length) {
                    err.println("--home exige um diretório");
                    return 2;
                }
                home = Paths.get(args[++i]);
            } else {
                rest.add(args[i]);
            }
        }
        if (rest.isEmpty() || rest.get(0).equals("help") || rest.get(0).equals("--help")) {
            out.print(USAGE);
            return rest.isEmpty() ? 2 : 0;
        }
        String cmd = rest.remove(0);
        try {
            return switch (cmd) {
                case "add" -> cmdAdd(home, rest, out, err);
                case "list" -> cmdList(home, out);
                case "search" -> cmdSearch(home, rest, out, err);
                default -> {
                    err.println("comando desconhecido: " + cmd);
                    err.print(USAGE);
                    yield 2;
                }
            };
        } catch (BuscaException e) {
            err.println("erro: " + e.getMessage());
            return 1;
        }
    }

    private static Path defaultHome() {
        String env = System.getenv("BUSCA_HOME");
        if (env != null && !env.isBlank()) {
            return Paths.get(env);
        }
        return Paths.get(System.getProperty("user.home"), ".busca");
    }

    private static int cmdAdd(Path home, List<String> args, PrintStream out, PrintStream err) {
        String url = null;
        String commit = null;
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (a.equals("--commit")) {
                if (i + 1 >= args.size()) {
                    err.println("--commit exige um identificador");
                    return 2;
                }
                commit = args.get(++i);
            } else if (url == null) {
                url = a;
            } else {
                err.println("argumento inesperado: " + a);
                return 2;
            }
        }
        if (url == null) {
            err.println("add exige a URL do repositório");
            return 2;
        }
        RepoStore store = new RepoStore(home, new GitRunner());
        RepoStore.AddResult r = store.add(url, commit);
        if (r.status() == RepoStore.Status.ALREADY_REGISTERED) {
            out.println("já cadastrado: " + r.entry().id() + " (commit " + r.entry().commit() + ")");
        } else {
            out.println("cadastrado: " + r.entry().id() + " (commit " + r.entry().commit() + ")");
        }
        return 0;
    }

    private static int cmdList(Path home, PrintStream out) {
        List<RepoStore.Entry> entries = new RepoStore(home, new GitRunner()).list();
        if (entries.isEmpty()) {
            out.println("nenhum repositório cadastrado");
        }
        for (RepoStore.Entry e : entries) {
            out.println(e.id() + "\t" + e.commit() + "\t" + e.url());
        }
        return 0;
    }

    private static int cmdSearch(Path home, List<String> args, PrintStream out, PrintStream err) {
        String pattern = null;
        String algoName = "kmp";
        boolean summaryOnly = false;
        boolean literal = false;
        for (int i = 0; i < args.size(); i++) {
            String a = args.get(i);
            if (!literal && a.equals("--")) {
                literal = true;
            } else if (!literal && a.equals("--algorithm")) {
                if (i + 1 >= args.size()) {
                    err.println("--algorithm exige kmp ou naive");
                    return 2;
                }
                algoName = args.get(++i);
            } else if (!literal && a.equals("--summary-only")) {
                summaryOnly = true;
            } else if (pattern == null) {
                pattern = a;
            } else {
                err.println("argumento inesperado: " + a);
                return 2;
            }
        }
        if (pattern == null) {
            err.println("search exige o padrão");
            return 2;
        }
        SearchAlgorithm algorithm = switch (algoName) {
            case "kmp" -> new KmpSearch();
            case "naive" -> new NaiveSearch();
            default -> null;
        };
        if (algorithm == null) {
            err.println("algoritmo desconhecido: " + algoName + " (use kmp ou naive)");
            return 2;
        }
        int[] cps = SearchEngine.validatePattern(pattern); // rejeita vazio / quebra de linha

        GitRunner git = new GitRunner();
        List<SearchEngine.Source> sources = new ArrayList<>();
        RepoStore store = new RepoStore(home, git);
        for (RepoStore.Entry e : store.list()) {
            sources.add(new SearchEngine.Source(e.id(), store.localPath(e)));
        }
        if (sources.isEmpty()) {
            throw new BuscaException("nenhum repositório cadastrado; use \"busca add URL\"");
        }
        final boolean print = !summaryOnly;
        SearchSummary s = new SearchEngine(git).search(sources, cps, algorithm, o -> {
            if (print) {
                out.println(o.repoId() + ":" + o.path() + ":" + o.line() + ":" + o.column() + ": " + o.lineText());
            }
        });
        printSummary(s, out, err);
        return 0;
    }

    private static void printSummary(SearchSummary s, PrintStream out, PrintStream err) {
        for (Map.Entry<String, Long> e : s.perFile.entrySet()) {
            out.println("Total arquivo " + e.getKey() + ": " + e.getValue());
        }
        for (Map.Entry<String, Long> e : s.perRepo.entrySet()) {
            out.println("Total repositório " + e.getKey() + ": " + e.getValue());
        }
        out.println("Total geral: " + s.totalOccurrences);
        out.println("Arquivos pesquisados: " + s.filesSearched + " (" + s.charsSearched + " caracteres)");
        StringBuilder ign = new StringBuilder();
        for (IgnoreReason r : IgnoreReason.values()) {
            if (ign.length() > 0) {
                ign.append(", ");
            }
            ign.append(r.label()).append(": ").append(s.ignored.get(r));
        }
        out.println("Arquivos ignorados: " + s.filesIgnored() + " (" + ign + ")");
        out.println("Algoritmo: " + s.algorithm + " | comprimento do padrão: " + s.patternLength);
        out.println("Comparações de caracteres: pré-processamento=" + s.preprocessingComparisons
                + ", busca=" + s.searchComparisons
                + ", total=" + (s.preprocessingComparisons + s.searchComparisons));
        for (Map.Entry<String, String> e : s.repoErrors.entrySet()) {
            err.println("aviso: repositório " + e.getKey() + " não pôde ser lido: " + e.getValue());
        }
    }
}
