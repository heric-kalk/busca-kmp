package br.ufrpe.busca.algo;

/**
 * Padrão já pré-processado. Pode ser reutilizado em quantos textos forem necessários; cada chamada
 * a {@link #search} é independente (não carrega estado entre textos, logo não há ocorrência que
 * atravesse a fronteira entre dois textos).
 */
public interface PreparedPattern {

    int length();

    /** Informa todas as ocorrências (inclusive sobrepostas) do padrão em {@code text}, em ordem crescente. */
    void search(int[] text, OccurrenceSink sink);

    /** Conveniência para testes e experimentos. */
    default int[] findAll(int[] text) {
        IntList list = new IntList();
        search(text, list);
        return list.toArray();
    }
}
