package br.ufrpe.busca.engine;

import br.ufrpe.busca.algo.ComparisonCounter;
import br.ufrpe.busca.algo.KmpSearch;
import br.ufrpe.busca.algo.NaiveSearch;
import br.ufrpe.busca.algo.PreparedPattern;
import br.ufrpe.busca.algo.SearchAlgorithm;
import br.ufrpe.busca.corpus.BuscaException;
import br.ufrpe.busca.corpus.GitRunner;
import br.ufrpe.busca.corpus.IgnoreReason;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static br.ufrpe.busca.testing.Check.assertEquals;
import static br.ufrpe.busca.testing.Check.assertThrows;
import static br.ufrpe.busca.testing.TestSupport.cp;
import static br.ufrpe.busca.testing.TestSupport.gitRepo;
import static br.ufrpe.busca.testing.TestSupport.tempDir;
import static br.ufrpe.busca.testing.TestSupport.utf8;

/** Testes de integração do motor: vários arquivos e repositórios, agregação e contrato da busca. */
public class EngineTest {

    private static final SearchEngine ENGINE = new SearchEngine(new GitRunner());

    private static SearchSummary run(List<SearchEngine.Source> sources, String pattern, SearchAlgorithm algo,
                                     List<Occurrence> out) {
        return ENGINE.search(sources, SearchEngine.validatePattern(pattern), algo, out::add);
    }

    private static List<SearchEngine.Source> twoRepos() {
        Map<String, byte[]> a = new LinkedHashMap<>();
        a.put("exemplo.txt", utf8("ABABABA\n"));
        a.put("sub/outro.txt", utf8("sem nada\nlinha ABA aqui\r\nfim ABA"));
        a.put("bin.dat", new byte[]{'A', 'B', 'A', 0});
        Map<String, byte[]> b = new LinkedHashMap<>();
        b.put("vazio.txt", new byte[0]);
        b.put("x.py", utf8("nenhuma\n"));
        // ocorrência "em potencial" que atravessaria a fronteira entre arquivos
        b.put("fim.txt", utf8("AB"));
        b.put("inicio.txt", utf8("ABxx"));
        Path ra = gitRepo(a);
        Path rb = gitRepo(b);
        return List.of(new SearchEngine.Source("org/demo", ra), new SearchEngine.Source("org/vazio", rb));
    }

    public void testExemploDoEnunciado() {
        List<Occurrence> occ = new ArrayList<>();
        SearchSummary s = run(twoRepos(), "ABA", new KmpSearch(), occ);
        assertEquals(List.of(
                new Occurrence("org/demo", "exemplo.txt", 1, 1, "ABABABA"),
                new Occurrence("org/demo", "exemplo.txt", 1, 3, "ABABABA"),
                new Occurrence("org/demo", "exemplo.txt", 1, 5, "ABABABA"),
                new Occurrence("org/demo", "sub/outro.txt", 2, 7, "linha ABA aqui"),
                new Occurrence("org/demo", "sub/outro.txt", 3, 5, "fim ABA")), occ);
        assertEquals(5L, s.totalOccurrences);
        // totais por arquivo (só com resultado) e por repositório (inclusive zero)
        Map<String, Long> perFile = new LinkedHashMap<>();
        perFile.put("org/demo:exemplo.txt", 3L);
        perFile.put("org/demo:sub/outro.txt", 2L);
        assertEquals(perFile, s.perFile);
        Map<String, Long> perRepo = new LinkedHashMap<>();
        perRepo.put("org/demo", 5L);
        perRepo.put("org/vazio", 0L);
        assertEquals(perRepo, s.perRepo);
    }

    public void testArquivosPesquisadosEIgnorados() {
        SearchSummary s = run(twoRepos(), "ABA", new KmpSearch(), new ArrayList<>());
        // pesquisados: exemplo, outro, vazio, x.py, fim, inicio = 6; ignorado: bin.dat (binário)
        assertEquals(6L, s.filesSearched);
        assertEquals(1L, s.filesIgnored());
        assertEquals(1L, s.ignored.get(IgnoreReason.BINARY));
        assertEquals(0L, s.ignored.get(IgnoreReason.INVALID_UTF8));
    }

    public void testNaoHaOcorrenciaAtravessandoFronteiraDeArquivos() {
        // fim.txt = "AB", inicio.txt = "ABxx": "ABAB" nunca ocorre
        for (SearchAlgorithm a : List.of(new NaiveSearch(), new KmpSearch())) {
            List<Occurrence> occ = new ArrayList<>();
            SearchSummary s = run(twoRepos(), "ABAB", a, occ);
            // só em exemplo.txt (ABABABA): posições 0 e 2 (sobrepostas); nenhuma vinda de fim.txt+inicio.txt
            assertEquals(2L, s.totalOccurrences);
            assertEquals(0L, s.perRepo.get("org/vazio"));
            for (Occurrence o : occ) {
                assertEquals("exemplo.txt", o.path());
            }
        }
    }

    public void testConsultaSemOcorrenciasEResultadoValido() {
        List<Occurrence> occ = new ArrayList<>();
        SearchSummary s = run(twoRepos(), "inexistente-xyz", new KmpSearch(), occ);
        assertEquals(0L, s.totalOccurrences);
        assertEquals(0, occ.size());
        assertEquals(0, s.perFile.size());
        assertEquals(2, s.perRepo.size()); // repositórios aparecem mesmo com total zero
        assertEquals(0L, s.perRepo.get("org/demo"));
        assertEquals(0L, s.perRepo.get("org/vazio"));
    }

    public void testKmpENaiveProduzemExatamenteAsMesmasOcorrencias() {
        List<SearchEngine.Source> src = twoRepos();
        for (String p : new String[]{"A", "AB", "ABA", "ABAB", " ABA", "fim", "ç", "x", "é"}) {
            List<Occurrence> k = new ArrayList<>();
            List<Occurrence> n = new ArrayList<>();
            run(src, p, new KmpSearch(), k);
            run(src, p, new NaiveSearch(), n);
            assertEquals(n, k, "ocorrências divergem para \"" + p + "\"");
        }
    }

    public void testComparacoesSaoDiscriminadas() {
        SearchSummary k = run(twoRepos(), "ABA", new KmpSearch(), new ArrayList<>());
        SearchSummary n = run(twoRepos(), "ABA", new NaiveSearch(), new ArrayList<>());
        assertEquals(true, k.preprocessingComparisons > 0, "KMP pré-processa");
        assertEquals(0L, n.preprocessingComparisons);
        assertEquals(true, k.searchComparisons > 0 && n.searchComparisons > 0, "ambos comparam na busca");
    }

    /** Embrulha um algoritmo contando quantas vezes o padrão é pré-processado. */
    private static final class CountingAlgorithm implements SearchAlgorithm {
        final SearchAlgorithm inner = new KmpSearch();
        int prepares;

        @Override
        public String name() {
            return "kmp-contado";
        }

        @Override
        public PreparedPattern prepare(int[] pattern, ComparisonCounter counter) {
            prepares++;
            return inner.prepare(pattern, counter);
        }
    }

    public void testTabelaDePrefixosCalculadaUmaVezPorConsulta() {
        CountingAlgorithm algo = new CountingAlgorithm();
        SearchSummary s = run(twoRepos(), "ABA", algo, new ArrayList<>());
        assertEquals(1, algo.prepares); // 2 repositórios e 6 arquivos pesquisados
        // o pré-processamento do padrão "ABA" custa o mesmo, qualquer que seja o corpus
        ComparisonCounter c = new ComparisonCounter();
        new KmpSearch().prepare(cp("ABA"), c);
        assertEquals(c.preprocessing(), s.preprocessingComparisons);
    }

    public void testPadraoInvalidoEhRejeitado() {
        assertThrows(BuscaException.class, () -> SearchEngine.validatePattern(""));
        assertThrows(BuscaException.class, () -> SearchEngine.validatePattern(null));
        assertThrows(BuscaException.class, () -> SearchEngine.validatePattern("a\nb"));
        assertThrows(BuscaException.class, () -> SearchEngine.validatePattern("a\rb"));
        assertEquals(4, SearchEngine.validatePattern("a b,").length); // espaço e pontuação fazem parte
    }

    public void testRepositorioIlegivelNaoImpedeOsDemais() {
        List<SearchEngine.Source> src = new ArrayList<>(twoRepos());
        Path inexistente = tempDir().resolve("nao-existe");
        src.add(1, new SearchEngine.Source("org/quebrado", inexistente));
        SearchSummary s = run(src, "ABA", new KmpSearch(), new ArrayList<>());
        assertEquals(5L, s.totalOccurrences);
        assertEquals(true, s.repoErrors.containsKey("org/quebrado"), "erro registrado");
        assertEquals(0L, s.perRepo.get("org/quebrado"));
    }

    public void testBuscaDeCaractereAcentuadoComColunaCorreta() {
        Path r = gitRepo(Map.of("t.txt", utf8("😀 ação\nvocê  ação")));
        List<Occurrence> occ = new ArrayList<>();
        run(List.of(new SearchEngine.Source("u/t", r)), "ação", new KmpSearch(), occ);
        assertEquals(List.of(new Occurrence("u/t", "t.txt", 1, 3, "😀 ação"),
                new Occurrence("u/t", "t.txt", 2, 7, "você  ação")), occ);
    }
}
