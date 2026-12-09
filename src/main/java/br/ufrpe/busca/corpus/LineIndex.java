package br.ufrpe.busca.corpus;

import java.util.Arrays;

/**
 * Converte posições (índices em pontos de código) em linha/coluna e extrai o conteúdo da linha.
 * Linhas terminam em {@code \n}; um {@code \r} imediatamente antes é removido do conteúdo exibido.
 * Custo: O(n) para construir, O(log L) por consulta de linha.
 */
public final class LineIndex {
    private final int[] text;
    private final int[] lineStarts;

    public LineIndex(int[] text) {
        this.text = text;
        int count = 1;
        for (int c : text) {
            if (c == '\n') {
                count++;
            }
        }
        lineStarts = new int[count];
        int line = 1;
        for (int i = 0; i < text.length; i++) {
            if (text[i] == '\n') {
                lineStarts[line++] = i + 1;
            }
        }
    }

    /** Linha (base 1) que contém a posição {@code offset}. */
    public int lineOf(int offset) {
        int idx = Arrays.binarySearch(lineStarts, offset);
        if (idx < 0) {
            idx = -idx - 2;
        }
        return idx + 1;
    }

    /** Coluna (base 1, em pontos de código) da posição {@code offset} dentro de sua linha. */
    public int columnOf(int offset) {
        return offset - lineStarts[lineOf(offset) - 1] + 1;
    }

    /** Conteúdo da linha (base 1), sem o terminador. */
    public String lineText(int line) {
        int start = lineStarts[line - 1];
        int end = line < lineStarts.length ? lineStarts[line] - 1 : text.length;
        if (end > start && text[end - 1] == '\r') {
            end--;
        }
        return new String(text, start, end - start);
    }
}
