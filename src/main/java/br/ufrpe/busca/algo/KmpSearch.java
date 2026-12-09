package br.ufrpe.busca.algo;

/**
 * Algoritmo de Knuth–Morris–Pratt.
 *
 * <p>A tabela de prefixos {@code pi[i]} guarda o comprimento do maior prefixo próprio de
 * {@code p[0..i]} que também é sufixo de {@code p[0..i]}. Ela é construída uma única vez em
 * {@link #prepare} e reutilizada em todas as chamadas de {@code search} (todos os arquivos).
 * Memória auxiliar: O(m).
 */
public final class KmpSearch implements SearchAlgorithm {

    @Override
    public String name() {
        return "kmp";
    }

    @Override
    public PreparedPattern prepare(int[] pattern, ComparisonCounter counter) {
        SearchAlgorithm.requireNonEmpty(pattern);
        int[] p = pattern.clone();
        return new Prepared(p, buildPrefixTable(p, counter), counter);
    }

    /** Tabela de prefixos (função de falha). Cada teste entre dois caracteres conta no pré-processamento. */
    public static int[] buildPrefixTable(int[] p, ComparisonCounter counter) {
        final int m = p.length;
        final int[] pi = new int[m];
        int k = 0;
        for (int i = 1; i < m; i++) {
            while (true) {
                counter.countPreprocessing();
                if (p[i] == p[k]) {
                    k++;
                    break;
                }
                if (k == 0) {
                    break;
                }
                k = pi[k - 1];
            }
            pi[i] = k;
        }
        return pi;
    }

    private static final class Prepared implements PreparedPattern {
        private final int[] p;
        private final int[] pi;
        private final ComparisonCounter counter;

        Prepared(int[] p, int[] pi, ComparisonCounter counter) {
            this.p = p;
            this.pi = pi;
            this.counter = counter;
        }

        @Override
        public int length() {
            return p.length;
        }

        @Override
        public void search(int[] text, OccurrenceSink sink) {
            final int n = text.length;
            final int m = p.length;
            int k = 0; // caracteres do padrão casados até aqui (sempre < m no início de cada iteração)
            for (int i = 0; i < n; i++) {
                while (true) {
                    counter.countSearch();
                    if (text[i] == p[k]) {
                        k++;
                        break;
                    }
                    if (k == 0) {
                        break;
                    }
                    k = pi[k - 1];
                }
                if (k == m) {
                    sink.accept(i - m + 1);
                    k = pi[m - 1]; // permite ocorrências sobrepostas, sem nova comparação
                }
            }
        }
    }
}
