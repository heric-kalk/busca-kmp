package br.ufrpe.busca.testing;

import br.ufrpe.busca.corpus.GitRunner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Utilitários de teste: diretórios temporários e repositórios Git locais (sem rede). */
public final class TestSupport {
    private static final List<Path> TEMP = new ArrayList<>();

    private TestSupport() {
    }

    public static synchronized Path tempDir() {
        try {
            Path p = Files.createTempDirectory("busca-test-");
            TEMP.add(p);
            return p;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static synchronized void cleanup() {
        for (Path p : TEMP) {
            try (Stream<Path> walk = Files.walk(p)) {
                walk.sorted(Comparator.reverseOrder()).forEach(x -> {
                    try {
                        Files.deleteIfExists(x);
                    } catch (IOException ignored) {
                        // melhor esforço
                    }
                });
            } catch (IOException ignored) {
                // melhor esforço
            }
        }
        TEMP.clear();
    }

    /** Cria um repositório Git local com os arquivos dados (versionados via git add, sem commit). */
    public static Path gitRepo(Map<String, byte[]> files) {
        return gitRepo(files, Map.of());
    }

    /** Idem, mais links simbólicos (caminho -> alvo) também versionados. */
    public static Path gitRepo(Map<String, byte[]> files, Map<String, String> symlinks) {
        try {
            Path dir = tempDir();
            GitRunner git = new GitRunner();
            git.runChecked(dir, "init", "--quiet");
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                Path f = dir.resolve(e.getKey());
                if (f.getParent() != null) {
                    Files.createDirectories(f.getParent());
                }
                Files.write(f, e.getValue());
            }
            for (Map.Entry<String, String> e : symlinks.entrySet()) {
                Files.createSymbolicLink(dir.resolve(e.getKey()), java.nio.file.Paths.get(e.getValue()));
            }
            git.runChecked(dir, "add", "-A", ".");
            return dir;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    public static int[] cp(String s) {
        return s.codePoints().toArray();
    }
}
