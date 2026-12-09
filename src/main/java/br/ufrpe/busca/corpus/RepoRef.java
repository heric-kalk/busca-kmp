package br.ufrpe.busca.corpus;

import java.util.Locale;

/** Identificação de um repositório público do GitHub (proprietário/nome). */
public record RepoRef(String owner, String name) {

    private static final String PREFIX = "https://github.com/";

    /**
     * Aceita {@code https://github.com/proprietario/nome}, com {@code .git} e/ou barra final opcionais.
     * A validação é estrita (apenas caracteres permitidos pelo GitHub) para que a URL nunca possa ser
     * interpretada como opção do Git nem apontar para outro protocolo.
     */
    public static RepoRef parse(String url) {
        if (url == null) {
            throw new BuscaException("URL ausente");
        }
        String s = url.trim();
        if (!s.startsWith(PREFIX)) {
            throw new BuscaException("URL não suportada (use https://github.com/proprietário/nome): " + url);
        }
        s = s.substring(PREFIX.length());
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".git")) {
            s = s.substring(0, s.length() - 4);
        }
        int slash = s.indexOf('/');
        if (slash <= 0 || slash != s.lastIndexOf('/') || slash == s.length() - 1) {
            throw new BuscaException("URL deve ter a forma https://github.com/proprietário/nome: " + url);
        }
        String owner = s.substring(0, slash);
        String name = s.substring(slash + 1);
        if (!validOwner(owner) || !validName(name)) {
            throw new BuscaException("proprietário ou nome de repositório inválido: " + url);
        }
        return new RepoRef(owner, name);
    }

    private static boolean validOwner(String s) {
        if (s.isEmpty() || s.length() > 39) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean validName(String s) {
        if (s.isEmpty() || s.length() > 100 || s.equals(".") || s.equals("..")) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    /** Identificador no formato proprietário/nome. */
    public String id() {
        return owner + "/" + name;
    }

    /** O GitHub ignora diferenças de caixa; usamos a forma minúscula para comparar e nomear diretórios. */
    public String key() {
        return id().toLowerCase(Locale.ROOT);
    }

    public String dirName() {
        return key().replace('/', '_');
    }

    public String cloneUrl() {
        return PREFIX + owner + "/" + name;
    }
}
