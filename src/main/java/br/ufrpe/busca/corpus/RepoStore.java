package br.ufrpe.busca.corpus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Cadastro persistente de repositórios e suas cópias locais.
 *
 * <pre>
 * home/
 *   registry.tsv           id \t url \t commit \t diretório
 *   repos/proprietario_nome/   cópia local (clone raso)
 * </pre>
 *
 * Uma clonagem acontece em diretório temporário e só entra no cadastro se tiver sucesso; o arquivo
 * do cadastro é reescrito de forma atômica. Falhas, portanto, nunca alteram o cadastro existente.
 */
public final class RepoStore {

    public record Entry(String id, String url, String commit, String dir) {
    }

    public enum Status {ADDED, ALREADY_REGISTERED}

    public record AddResult(Status status, Entry entry) {
    }

    private final Path home;
    private final GitRunner git;

    public RepoStore(Path home, GitRunner git) {
        this.home = home;
        this.git = git;
    }

    public Path reposDir() {
        return home.resolve("repos");
    }

    public Path registryFile() {
        return home.resolve("registry.tsv");
    }

    public Path localPath(Entry e) {
        return reposDir().resolve(e.dir());
    }

    public List<Entry> list() {
        Path f = registryFile();
        if (!Files.exists(f)) {
            return List.of();
        }
        List<Entry> out = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\t", -1);
                if (parts.length != 4) {
                    throw new BuscaException("cadastro corrompido em " + f + ": linha inválida: " + line);
                }
                out.add(new Entry(parts[0], parts[1], parts[2], parts[3]));
            }
        } catch (IOException e) {
            throw new BuscaException("não foi possível ler o cadastro " + f + ": " + e.getMessage(), e);
        }
        return out;
    }

    public AddResult add(String url) {
        return add(url, null);
    }

    /**
     * Cadastra um repositório. Com {@code commit} (40 dígitos hexadecimais), obtém exatamente aquele
     * commit (raso); sem ele, usa {@code git clone --depth 1}.
     */
    public AddResult add(String url, String commit) {
        RepoRef ref = RepoRef.parse(url);
        if (commit != null && !isFullSha(commit)) {
            throw new BuscaException("--commit exige o identificador completo (40 dígitos hexadecimais)");
        }
        List<Entry> current = list();
        for (Entry e : current) {
            if (e.id().toLowerCase(java.util.Locale.ROOT).equals(ref.key())) {
                return new AddResult(Status.ALREADY_REGISTERED, e);
            }
        }
        Path tmp = null;
        try {
            Files.createDirectories(reposDir());
            tmp = Files.createTempDirectory(reposDir(), ".tmp-clone-");
            if (commit == null) {
                git.runChecked(null, "clone", "--depth", "1", "--no-tags", "--quiet", "--", ref.cloneUrl(),
                        tmp.toString());
            } else {
                git.runChecked(tmp, "init", "--quiet");
                git.runChecked(tmp, "remote", "add", "origin", ref.cloneUrl());
                git.runChecked(tmp, "fetch", "--depth", "1", "--no-tags", "--quiet", "origin", commit);
                git.runChecked(tmp, "-c", "advice.detachedHead=false", "checkout", "--quiet", "--detach",
                        "FETCH_HEAD");
            }
            String head = git.runChecked(tmp, "rev-parse", "HEAD").stdoutText().trim();
            Path dest = reposDir().resolve(ref.dirName());
            if (Files.exists(dest)) {
                // resto de uma execução interrompida: não consta no cadastro, portanto é seguro substituir
                deleteRecursively(dest);
            }
            move(tmp, dest);
            tmp = null;
            Entry entry = new Entry(ref.id(), ref.cloneUrl(), head, ref.dirName());
            List<Entry> updated = new ArrayList<>(current);
            updated.add(entry);
            writeRegistry(updated);
            return new AddResult(Status.ADDED, entry);
        } catch (IOException e) {
            throw new BuscaException("erro de E/S ao cadastrar " + url + ": " + e.getMessage(), e);
        } finally {
            if (tmp != null) {
                deleteQuietly(tmp);
            }
        }
    }

    private void writeRegistry(List<Entry> entries) throws IOException {
        Files.createDirectories(home);
        Path tmp = Files.createTempFile(home, "registry", ".tmp");
        try {
            StringBuilder sb = new StringBuilder();
            for (Entry e : entries) {
                sb.append(e.id()).append('\t').append(e.url()).append('\t').append(e.commit()).append('\t')
                        .append(e.dir()).append('\n');
            }
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            move(tmp, registryFile());
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static boolean isFullSha(String s) {
        if (s.length() != 40) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    private static void deleteQuietly(Path p) {
        try {
            deleteRecursively(p);
        } catch (IOException ignored) {
            // melhor esforço
        }
    }

    private static void deleteRecursively(Path p) throws IOException {
        if (!Files.exists(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(p)) {
            for (Path x : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                // arquivos somente-leitura do .git podem exigir permissão de escrita no diretório pai
                Files.deleteIfExists(x);
            }
        }
    }
}
