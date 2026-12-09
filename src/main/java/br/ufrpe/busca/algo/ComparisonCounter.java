package br.ufrpe.busca.algo;

/**
 * Contador de comparações entre caracteres, discriminando pré-processamento e busca.
 * Cada teste de igualdade/desigualdade entre dois caracteres conta uma comparação;
 * testes de índices (limites de laços, k == 0 etc.) não contam.
 */
public final class ComparisonCounter {
    private long preprocessing;
    private long search;

    public void countPreprocessing() {
        preprocessing++;
    }

    public void countSearch() {
        search++;
    }

    public long preprocessing() {
        return preprocessing;
    }

    public long search() {
        return search;
    }

    public long total() {
        return preprocessing + search;
    }
}
