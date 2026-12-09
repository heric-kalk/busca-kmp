package br.ufrpe.busca.engine;

import br.ufrpe.busca.algo.ComparisonCounter;
import br.ufrpe.busca.algo.IntList;
import br.ufrpe.busca.algo.PreparedPattern;
import br.ufrpe.busca.algo.SearchAlgorithm;
import br.ufrpe.busca.corpus.BuscaException;
import br.ufrpe.busca.corpus.GitRunner;
import br.ufrpe.busca.corpus.LineIndex;
import br.ufrpe.busca.corpus.RepoFiles;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Orquestra uma consulta: valida o padrão, pré-processa-o uma única vez, percorre os arquivos de todos
 * os repositórios (cada um é uma unidade independente de busca) e agrega os totais. Não acessa a rede.
 */
public final class SearchEngine {

    /** Repositório local a pesquisar. */
    public record Source(String repoId, Path dir) {
    }

    private final GitRunner git;

    public SearchEngine(GitRunner git) {
        this.git = git;
    }

    /** Rejeita padrão vazio ou com quebra de linha; devolve os pontos de código. */
    public static int[] validatePattern(String pattern) {
        if (pattern == null || pattern.isEmpty()) {
            throw new BuscaException("padrão vazio: informe uma cadeia não vazia");
        }
        int[] cps = pattern.codePoints().toArray();
        for (int c : cps) {
            if (c == '\n' || c == '\r') {
                throw new BuscaException("o padrão não pode conter quebras de linha");
            }
        }
        return cps;
    }

    public SearchSummary search(List<Source> sources, int[] pattern, SearchAlgorithm algorithm,
                                Consumer<Occurrence> onOccurrence) {
        ComparisonCounter counter = new ComparisonCounter();
        // Pré-processamento UMA vez por consulta; reutilizado em todos os arquivos de todos os repositórios.
        PreparedPattern prepared = algorithm.prepare(pattern, counter);
        SearchSummary summary = new SearchSummary(algorithm.name(), pattern.length);

        for (Source src : sources) {
            summary.perRepo.put(src.repoId(), 0L);
            List<String> files;
            try {
                files = RepoFiles.listVersioned(git, src.dir());
            } catch (BuscaException e) {
                summary.repoErrors.put(src.repoId(), e.getMessage());
                continue;
            }
            for (String rel : files) {
                RepoFiles.Loaded loaded = RepoFiles.load(src.dir(), rel);
                if (loaded.isIgnored()) {
                    summary.ignored.merge(loaded.ignored(), 1L, Long::sum);
                    continue;
                }
                int[] text = loaded.text();
                summary.filesSearched++;
                summary.charsSearched += text.length;
                IntList hits = new IntList();
                prepared.search(text, hits);
                if (hits.size() == 0) {
                    continue;
                }
                LineIndex index = new LineIndex(text);
                for (int i = 0; i < hits.size(); i++) {
                    int off = hits.get(i);
                    int line = index.lineOf(off);
                    onOccurrence.accept(new Occurrence(src.repoId(), rel, line, index.columnOf(off),
                            index.lineText(line)));
                }
                summary.perFile.put(src.repoId() + ":" + rel, (long) hits.size());
                summary.perRepo.merge(src.repoId(), (long) hits.size(), Long::sum);
                summary.totalOccurrences += hits.size();
            }
        }
        summary.preprocessingComparisons = counter.preprocessing();
        summary.searchComparisons = counter.search();
        return summary;
    }
}
