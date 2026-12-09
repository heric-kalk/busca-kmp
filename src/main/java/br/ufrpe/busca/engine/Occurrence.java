package br.ufrpe.busca.engine;

/** Uma ocorrência: linha e coluna iniciais (base 1, em pontos de código) e o conteúdo da linha. */
public record Occurrence(String repoId, String path, int line, int column, String lineText) {
}
