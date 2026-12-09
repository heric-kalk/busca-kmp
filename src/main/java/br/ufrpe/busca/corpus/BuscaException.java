package br.ufrpe.busca.corpus;

/** Falha operacional (URL inválida, clonagem, leitura do cadastro...) com mensagem apresentável ao usuário. */
public class BuscaException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BuscaException(String message) {
        super(message);
    }

    public BuscaException(String message, Throwable cause) {
        super(message, cause);
    }
}
