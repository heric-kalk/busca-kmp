package br.ufrpe.busca.algo;

/** Recebe a posição inicial (índice em pontos de código, base 0) de cada ocorrência, em ordem crescente. */
@FunctionalInterface
public interface OccurrenceSink {
    void accept(int start);
}
