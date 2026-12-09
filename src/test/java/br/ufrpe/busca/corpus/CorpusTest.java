package br.ufrpe.busca.corpus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static br.ufrpe.busca.testing.Check.assertEquals;
import static br.ufrpe.busca.testing.Check.assertThrows;
import static br.ufrpe.busca.testing.Check.assertTrue;
import static br.ufrpe.busca.testing.TestSupport.cp;
import static br.ufrpe.busca.testing.TestSupport.gitRepo;
import static br.ufrpe.busca.testing.TestSupport.tempDir;
import static br.ufrpe.busca.testing.TestSupport.utf8;

/** Testes da camada de corpus: URLs, cadastro, seleção/decodificação de arquivos e linha/coluna. */
public class CorpusTest {

    // ---- URLs ----

    public void testUrlsValidas() {
        assertEquals("pallets/flask", RepoRef.parse("https://github.com/pallets/flask").id());
        assertEquals("psf/requests", RepoRef.parse("https://github.com/psf/requests.git").id());
        assertEquals("a-b/c_d.e", RepoRef.parse("  https://github.com/a-b/c_d.e/ ").id());
        assertEquals("pallets_flask", RepoRef.parse("https://github.com/Pallets/Flask").dirName());
    }

    public void testUrlsInvalidasSaoRejeitadas() {
        String[] bad = {
                "", "flask", "http://github.com/pallets/flask", "https://gitlab.com/a/b",
                "https://github.com/pallets", "https://github.com/pallets/flask/issues",
                "https://github.com//flask", "https://github.com/pal lets/flask",
                "https://github.com/-x/..", "file:///etc/passwd", "--upload-pack=evil",
                "https://github.com/a/b;rm -rf /",
        };
        for (String u : bad) {
            assertThrows(BuscaException.class, () -> RepoRef.parse(u));
        }
        assertThrows(BuscaException.class, () -> RepoRef.parse(null));
    }

    // ---- linha e coluna ----

    public void testLinhaEColuna() {
        int[] t = cp("ab\ncde\n\nf");
        LineIndex idx = new LineIndex(t);
        assertEquals(1, idx.lineOf(0));
        assertEquals(1, idx.columnOf(0));
        assertEquals(1, idx.lineOf(1));
        assertEquals(2, idx.columnOf(1));
        assertEquals(2, idx.lineOf(3));
        assertEquals(1, idx.columnOf(3));
        assertEquals(3, idx.columnOf(5));
        assertEquals(4, idx.lineOf(8)); // linha 3 está vazia (offset 7 é o seu \n)
        assertEquals("cde", idx.lineText(2));
        assertEquals("", idx.lineText(3));
        assertEquals("f", idx.lineText(4));
    }

    public void testColunaEmPontosDeCodigoUnicode() {
        int[] t = cp("😀a😀a\nção");
        LineIndex idx = new LineIndex(t);
        assertEquals(2, idx.columnOf(1)); // o primeiro 'a'
        assertEquals(4, idx.columnOf(3)); // o segundo 'a'
        assertEquals("😀a😀a", idx.lineText(1));
        assertEquals(1, idx.columnOf(5));
        assertEquals("ção", idx.lineText(2));
    }

    public void testFimDeLinhaCrlfNaoApareceNoConteudo() {
        LineIndex idx = new LineIndex(cp("abc\r\nxyz"));
        assertEquals("abc", idx.lineText(1));
        assertEquals("xyz", idx.lineText(2));
        assertEquals(2, idx.lineOf(5));
        assertEquals(1, idx.columnOf(5));
    }

    public void testTextoVazioTemUmaLinhaVazia() {
        LineIndex idx = new LineIndex(new int[0]);
        assertEquals("", idx.lineText(1));
    }

    // ---- decodificação ----

    public void testDecodificacao() {
        assertTrue(RepoFiles.decode(utf8("olá, 😀")).text().length == 6, "pontos de código de 'olá, 😀'");
        assertEquals(0, RepoFiles.decode(new byte[0]).text().length);
        assertEquals(IgnoreReason.BINARY, RepoFiles.decode(new byte[]{'a', 0, 'b'}).ignored());
        // UTF-8 truncado/ilegal
        assertEquals(IgnoreReason.INVALID_UTF8, RepoFiles.decode(new byte[]{'a', (byte) 0xC3, 0x28}).ignored());
        assertEquals(IgnoreReason.INVALID_UTF8, RepoFiles.decode(new byte[]{(byte) 0xFF, (byte) 0xFE}).ignored());
        // Latin-1 "ação" não é UTF-8 válido
        assertEquals(IgnoreReason.INVALID_UTF8,
                RepoFiles.decode(new byte[]{'a', (byte) 0xE7, (byte) 0xE3, 'o'}).ignored());
    }

    // ---- seleção de arquivos em um repositório Git real (local) ----

    public void testSelecaoApenasVersionadosRegularesETextuais() throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("a.txt", utf8("hello\n"));
        files.put("dir/b.py", utf8("import os\n"));
        files.put("img.bin", new byte[]{1, 2, 0, 3});
        files.put("latin1.txt", new byte[]{'a', (byte) 0xE7, (byte) 0xE3, 'o'});
        files.put("vazio.txt", new byte[0]);
        Path repo = gitRepo(files, Map.of("link.txt", "a.txt"));
        // arquivo não versionado e conteúdo da pasta .git jamais entram
        Files.writeString(repo.resolve("nao-versionado.txt"), "x");

        List<String> listed = RepoFiles.listVersioned(new GitRunner(), repo);
        assertEquals(List.of("a.txt", "dir/b.py", "img.bin", "latin1.txt", "link.txt", "vazio.txt"), listed);

        List<String> searched = new ArrayList<>();
        Map<IgnoreReason, Integer> ignored = new LinkedHashMap<>();
        for (String rel : listed) {
            RepoFiles.Loaded l = RepoFiles.load(repo, rel);
            if (l.isIgnored()) {
                ignored.merge(l.ignored(), 1, Integer::sum);
            } else {
                searched.add(rel);
            }
        }
        assertEquals(List.of("a.txt", "dir/b.py", "vazio.txt"), searched);
        assertEquals(1, ignored.get(IgnoreReason.BINARY));
        assertEquals(1, ignored.get(IgnoreReason.INVALID_UTF8));
        assertEquals(1, ignored.get(IgnoreReason.NOT_REGULAR)); // link simbólico não é seguido
    }

    public void testCaminhoForaDoRepositorioEhIgnorado() {
        Path repo = tempDir();
        assertEquals(IgnoreReason.NOT_REGULAR, RepoFiles.load(repo, "../x").ignored());
    }

    // ---- cadastro (com Git simulado: sem rede) ----

    /** Dublê de Git: "clona" criando um arquivo; URLs com "falha" simulam erro de clonagem. */
    private static final class FakeGit extends GitRunner {
        int clones;

        @Override
        public Result run(Path dir, String... args) {
            try {
                switch (args[0]) {
                    case "clone": {
                        clones++;
                        String url = args[args.length - 2];
                        if (url.contains("falha")) {
                            return new Result(128, new byte[0], "fatal: repository not found");
                        }
                        Path target = Path.of(args[args.length - 1]);
                        Files.writeString(target.resolve("README.md"), "oi");
                        return new Result(0, new byte[0], "");
                    }
                    case "rev-parse":
                        return new Result(0, utf8("0123456789abcdef0123456789abcdef01234567\n"), "");
                    default:
                        return new Result(0, new byte[0], "");
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
    }

    public void testCadastroPersisteEEvitaDuplicatas() {
        Path home = tempDir();
        FakeGit git = new FakeGit();
        RepoStore store = new RepoStore(home, git);
        RepoStore.AddResult r = store.add("https://github.com/pallets/flask");
        assertEquals(RepoStore.Status.ADDED, r.status());
        assertEquals("pallets/flask", r.entry().id());
        assertTrue(Files.exists(store.localPath(r.entry()).resolve("README.md")), "cópia local deve existir");

        // nova instância: o cadastro persiste entre execuções
        RepoStore again = new RepoStore(home, git);
        assertEquals(1, again.list().size());
        assertEquals("0123456789abcdef0123456789abcdef01234567", again.list().get(0).commit());

        // repetido (inclusive com outra caixa): não clona de novo e não altera o cadastro
        RepoStore.AddResult dup = again.add("https://github.com/Pallets/FLASK.git");
        assertEquals(RepoStore.Status.ALREADY_REGISTERED, dup.status());
        assertEquals(1, git.clones);
        assertEquals(1, again.list().size());
    }

    public void testFalhaDeClonagemNaoAlteraCadastroNemDeixaRestos() throws IOException {
        Path home = tempDir();
        FakeGit git = new FakeGit();
        RepoStore store = new RepoStore(home, git);
        store.add("https://github.com/pallets/flask");
        String before = Files.readString(store.registryFile());

        BuscaException e = assertThrows(BuscaException.class, () -> store.add("https://github.com/x/falha"));
        assertTrue(e.getMessage().contains("not found"), "mensagem do git deve ser repassada: " + e.getMessage());
        assertEquals(before, Files.readString(store.registryFile()));
        assertEquals(1, store.list().size());
        try (var s = Files.list(store.reposDir())) {
            assertEquals(1L, s.count()); // só pallets_flask; o temporário foi removido
        }
    }

    public void testCommitInvalidoERejeitadoAntesDeQualquerGit() {
        Path home = tempDir();
        FakeGit git = new FakeGit();
        RepoStore store = new RepoStore(home, git);
        assertThrows(BuscaException.class, () -> store.add("https://github.com/a/b", "main"));
        assertThrows(BuscaException.class, () -> store.add("https://github.com/a/b", "abc123"));
        assertEquals(0, git.clones);
        assertEquals(0, store.list().size());
    }

    public void testCadastroCorrompidoGeraErroClaro() throws IOException {
        Path home = tempDir();
        Files.writeString(home.resolve("registry.tsv"), "linha-sem-tabs\n");
        assertThrows(BuscaException.class, () -> new RepoStore(home, new GitRunner()).list());
    }
}
