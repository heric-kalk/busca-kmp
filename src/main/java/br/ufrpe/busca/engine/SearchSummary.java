package br.ufrpe.busca.engine;

import br.ufrpe.busca.corpus.IgnoreReason;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Totais e estatísticas de uma consulta sobre o corpus. */
public final class SearchSummary {
    public final String algorithm;
    public final int patternLength;
    /** Total de ocorrências em todo o corpus (z). */
    public long totalOccurrences;
    public long filesSearched;
    public long charsSearched;
    public final Map<IgnoreReason, Long> ignored = new EnumMap<>(IgnoreReason.class);
    /** Chave "repo:caminho"; somente arquivos com pelo menos uma ocorrência. */
    public final Map<String, Long> perFile = new LinkedHashMap<>();
    /** Todos os repositórios consultados, inclusive com total zero. */
    public final Map<String, Long> perRepo = new LinkedHashMap<>();
    /** Repositórios que não puderam ser lidos (repo -> mensagem). */
    public final Map<String, String> repoErrors = new LinkedHashMap<>();
    public long preprocessingComparisons;
    public long searchComparisons;

    public SearchSummary(String algorithm, int patternLength) {
        this.algorithm = algorithm;
        this.patternLength = patternLength;
        for (IgnoreReason r : IgnoreReason.values()) {
            ignored.put(r, 0L);
        }
    }

    public long filesIgnored() {
        long s = 0;
        for (long v : ignored.values()) {
            s += v;
        }
        return s;
    }
}
