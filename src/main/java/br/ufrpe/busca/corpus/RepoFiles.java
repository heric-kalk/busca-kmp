package br.ufrpe.busca.corpus;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Seleção e leitura dos arquivos de uma cópia local. Não conhece os algoritmos de busca. */
public final class RepoFiles {

    /** Resultado da leitura de um arquivo: ou {@code text} (pontos de código) ou {@code ignored}. */
    public record Loaded(int[] text, IgnoreReason ignored) {
        public static Loaded of(int[] text) {
            return new Loaded(text, null);
        }

        public static Loaded ignore(IgnoreReason reason) {
            return new Loaded(null, reason);
        }

        public boolean isIgnored() {
            return ignored != null;
        }
    }

    private RepoFiles() {
    }

    /** Caminhos versionados ({@code git ls-files -z}), relativos à raiz do repositório, em ordem. */
    public static List<String> listVersioned(GitRunner git, Path repoDir) {
        GitRunner.Result r = git.runChecked(repoDir, "ls-files", "-z");
        List<String> out = new ArrayList<>();
        byte[] b = r.stdout();
        int start = 0;
        for (int i = 0; i < b.length; i++) {
            if (b[i] == 0) {
                if (i > start) {
                    String path = new String(b, start, i - start, StandardCharsets.UTF_8);
                    if (!isInsideDotGit(path)) {
                        out.add(path);
                    }
                }
                start = i + 1;
            }
        }
        return out;
    }

    private static boolean isInsideDotGit(String rel) {
        return rel.equals(".git") || rel.startsWith(".git/");
    }

    /** Lê e decodifica um arquivo versionado; não segue links simbólicos. */
    public static Loaded load(Path repoDir, String relativePath) {
        Path root = repoDir.toAbsolutePath().normalize();
        Path file;
        try {
            file = root.resolve(relativePath).normalize();
        } catch (java.nio.file.InvalidPathException e) {
            // nome que a JVM não consegue representar (ex.: locale não UTF-8): conta como erro de leitura
            return Loaded.ignore(IgnoreReason.READ_ERROR);
        }
        if (!file.startsWith(root)) {
            return Loaded.ignore(IgnoreReason.NOT_REGULAR);
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return Loaded.ignore(IgnoreReason.NOT_REGULAR);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException | OutOfMemoryError e) {
            return Loaded.ignore(IgnoreReason.READ_ERROR);
        }
        return decode(bytes);
    }

    /** Decodificação estrita: byte 0 => binário; UTF-8 inválido => ignorado. */
    public static Loaded decode(byte[] bytes) {
        for (byte b : bytes) {
            if (b == 0) {
                return Loaded.ignore(IgnoreReason.BINARY);
            }
        }
        try {
            String s = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            return Loaded.of(s.codePoints().toArray());
        } catch (CharacterCodingException e) {
            return Loaded.ignore(IgnoreReason.INVALID_UTF8);
        }
    }
}
