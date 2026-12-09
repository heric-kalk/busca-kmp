package br.ufrpe.busca.corpus;

/** Motivos pelos quais um arquivo versionado não é pesquisado. */
public enum IgnoreReason {
    /** Link simbólico, submódulo ou qualquer entrada que não seja arquivo regular. */
    NOT_REGULAR("não regulares/links simbólicos"),
    /** Contém o byte 0 (critério usual do Git para considerar um arquivo binário). */
    BINARY("binários"),
    /** Bytes que não formam UTF-8 válido. */
    INVALID_UTF8("UTF-8 inválido"),
    /** Falha ao ler o arquivo. */
    READ_ERROR("erro de leitura");

    private final String label;

    IgnoreReason(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
