package br.ufrpe.busca.algo;

/**
 * Contrato comum dos algoritmos de busca de padrões. O texto e o padrão são sequências de pontos de
 * código Unicode, comparados literalmente (com distinção de caixa, sem normalização).
 *
 * <p>Os algoritmos não conhecem arquivos, Git ou apresentação: apenas recebem vetores de inteiros.
 */
public interface SearchAlgorithm {

    String name();

    /**
     * Pré-processa o padrão. As comparações feitas aqui são somadas em
     * {@link ComparisonCounter#preprocessing()}; as feitas depois, em
     * {@link ComparisonCounter#search()}.
     *
     * @throws IllegalArgumentException se o padrão for vazio
     */
    PreparedPattern prepare(int[] pattern, ComparisonCounter counter);

    static void requireNonEmpty(int[] pattern) {
        if (pattern == null || pattern.length == 0) {
            throw new IllegalArgumentException("o padrão não pode ser vazio");
        }
    }
}
