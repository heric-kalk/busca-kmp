package br.ufrpe.busca.algo;

/** Busca ingênua: testa cada alinhamento possível. Sem pré-processamento; memória auxiliar O(1). */
public final class NaiveSearch implements SearchAlgorithm {

    @Override
    public String name() {
        return "naive";
    }

    @Override
    public PreparedPattern prepare(int[] pattern, ComparisonCounter counter) {
        SearchAlgorithm.requireNonEmpty(pattern);
        return new Prepared(pattern.clone(), counter);
    }

    private static final class Prepared implements PreparedPattern {
        private final int[] p;
        private final ComparisonCounter counter;

        Prepared(int[] p, ComparisonCounter counter) {
            this.p = p;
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
            for (int i = 0; i + m <= n; i++) {
                int j = 0;
                while (j < m) {
                    counter.countSearch();
                    if (text[i + j] != p[j]) {
                        break;
                    }
                    j++;
                }
                if (j == m) {
                    sink.accept(i);
                }
            }
        }
    }
}
