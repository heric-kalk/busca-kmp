package br.ufrpe.busca.algo;

import java.util.Arrays;

/** Lista crescente de inteiros primitivos (posições de ocorrências). */
public final class IntList implements OccurrenceSink {
    private int[] data = new int[16];
    private int size;

    public void add(int value) {
        if (size == data.length) {
            data = Arrays.copyOf(data, size * 2);
        }
        data[size++] = value;
    }

    @Override
    public void accept(int start) {
        add(start);
    }

    public int size() {
        return size;
    }

    public int get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException(index);
        }
        return data[index];
    }

    public void clear() {
        size = 0;
    }

    public int[] toArray() {
        return Arrays.copyOf(data, size);
    }
}
