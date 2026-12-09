package br.ufrpe.busca.algo;

import java.util.List;
import java.util.Random;

import static br.ufrpe.busca.testing.Check.assertArrayEquals;
import static br.ufrpe.busca.testing.Check.assertEquals;
import static br.ufrpe.busca.testing.Check.assertThrows;
import static br.ufrpe.busca.testing.Check.assertTrue;
import static br.ufrpe.busca.testing.TestSupport.cp;

/** Testes de corretude dos algoritmos, com resultados esperados explícitos (valem para ambos). */
public class AlgorithmsTest {

    private static final List<SearchAlgorithm> ALGOS = List.of(new NaiveSearch(), new KmpSearch());

    private static int[] find(SearchAlgorithm a, String pattern, String text) {
        return a.prepare(cp(pattern), new ComparisonCounter()).findAll(cp(text));
    }

    /** Verifica o mesmo resultado esperado nos dois algoritmos. */
    private static void expect(String pattern, String text, int... expected) {
        for (SearchAlgorithm a : ALGOS) {
            assertArrayEquals(expected, find(a, pattern, text), a.name() + " padrão=\"" + pattern + "\"");
        }
    }

    // ---- tabela da seção 7 do enunciado ----

    public void testTextoVazioENenhumaOcorrencia() {
        expect("a", "");
        expect("abc", "");
    }

    public void testPadraoMaiorQueTexto() {
        expect("abcd", "abc");
        expect("ab", "a");
    }

    public void testPadraoVazioEhRejeitado() {
        for (SearchAlgorithm a : ALGOS) {
            assertThrows(IllegalArgumentException.class, () -> a.prepare(new int[0], new ComparisonCounter()));
            assertThrows(IllegalArgumentException.class, () -> a.prepare(null, new ComparisonCounter()));
        }
    }

    public void testPadraoIgualAoTexto() {
        expect("abcde", "abcde", 0);
        expect("a", "a", 0);
    }

    public void testPadraoDeUmCaractere() {
        expect("a", "banana", 1, 3, 5);
        expect("x", "banana");
    }

    public void testOcorrenciasSobrepostas() {
        expect("ABA", "ABABABA", 0, 2, 4);
        expect("AA", "AAAA", 0, 1, 2);
        expect("aa", "aaaaa", 0, 1, 2, 3);
    }

    public void testPrefixosESufixosRepetidos() {
        // falhas parciais longas antes do casamento
        expect("ABABCABAB", "ABABDABACDABABCABAB", 10);
        expect("AAAB", "AAAAAB", 2);
        expect("AABAACAABAA", "AABAACAABAAXAABAACAABAA", 0, 12);
        expect("ABABAC", "ABABABABAC", 4);
        expect("aaab", "aaaaaaaab", 5);
    }

    public void testPadraoAusenteEDiferencaDeCaixa() {
        expect("xyz", "abcabcabc");
        expect("ABC", "abcabc");
        expect("abc", "ABCABC");
        expect("Return", "return Return RETURN", 7);
    }

    public void testEspacosPontuacaoEAcentos() {
        expect("import os", "x\nimport os\nimport osx", 2, 12);
        expect("a, b;", "f(a, b; a,b;)", 2);
        expect("ação", "ação 😀 ação", 0, 7);
        // sem normalização: "é" pré-composto != "e" + acento combinante
        expect("é", "é");
        expect("é", "café");
        expect("é", "café", 3);
    }

    public void testPosicoesSaoEmPontosDeCodigoNaoEmUnidadesUtf16() {
        // 😀 ocupa 2 unidades UTF-16 mas é 1 caractere Unicode
        expect("a", "😀a😀a", 1, 3);
    }

    // ---- tabela de prefixos ----

    public void testTabelaDePrefixos() {
        assertArrayEquals(new int[]{0, 0, 1, 2, 0, 1, 2, 3, 4},
                KmpSearch.buildPrefixTable(cp("ABABCABAB"), new ComparisonCounter()));
        assertArrayEquals(new int[]{0, 1, 2, 3}, KmpSearch.buildPrefixTable(cp("AAAA"), new ComparisonCounter()));
        assertArrayEquals(new int[]{0, 1, 0, 1, 2, 0, 1, 2, 3, 4, 5},
                KmpSearch.buildPrefixTable(cp("AABAACAABAA"), new ComparisonCounter()));
        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, KmpSearch.buildPrefixTable(cp("ABCDE"), new ComparisonCounter()));
        assertArrayEquals(new int[]{0, 1, 2, 0}, KmpSearch.buildPrefixTable(cp("AAAB"), new ComparisonCounter()));
        assertArrayEquals(new int[]{0}, KmpSearch.buildPrefixTable(cp("A"), new ComparisonCounter()));
    }

    // ---- contagem de comparações ----

    public void testContagemNaiveExata() {
        ComparisonCounter c = new ComparisonCounter();
        PreparedPattern p = new NaiveSearch().prepare(cp("XY"), c);
        p.findAll(cp("ABCD")); // 3 alinhamentos, 1 comparação cada
        assertEquals(0L, c.preprocessing());
        assertEquals(3L, c.search());

        ComparisonCounter c2 = new ComparisonCounter();
        PreparedPattern p2 = new NaiveSearch().prepare(cp("AA"), c2);
        p2.findAll(cp("AAAA")); // 3 alinhamentos, 2 comparações cada
        assertEquals(6L, c2.search());
    }

    public void testContagemKmpExata() {
        ComparisonCounter c = new ComparisonCounter();
        PreparedPattern p = new KmpSearch().prepare(cp("AB"), c);
        assertEquals(1L, c.preprocessing()); // compara p[1] com p[0]
        assertEquals(0L, c.search());
        assertArrayEquals(new int[]{0, 2}, p.findAll(cp("ABAB")));
        assertEquals(4L, c.search());

        ComparisonCounter c2 = new ComparisonCounter();
        PreparedPattern p2 = new KmpSearch().prepare(cp("AA"), c2);
        assertEquals(1L, c2.preprocessing());
        assertArrayEquals(new int[]{0, 1, 2}, p2.findAll(cp("AAAA")));
        assertEquals(4L, c2.search());
    }

    public void testPrepareNaoContaComparacoesDeBuscaENaiveNaoPreProcessa() {
        ComparisonCounter c = new ComparisonCounter();
        new KmpSearch().prepare(cp("ABABCABAB"), c);
        assertTrue(c.preprocessing() > 0, "KMP deve ter comparações de pré-processamento");
        assertEquals(0L, c.search());
        ComparisonCounter n = new ComparisonCounter();
        new NaiveSearch().prepare(cp("ABABCABAB"), n);
        assertEquals(0L, n.total());
    }

    public void testLimiteLinearDoKmp() {
        Random rnd = new Random(7);
        for (int iter = 0; iter < 300; iter++) {
            int[] text = randomText(rnd, 2, 500);
            int[] pat = randomText(rnd, 2, 12);
            if (pat.length == 0) {
                continue;
            }
            ComparisonCounter c = new ComparisonCounter();
            PreparedPattern p = new KmpSearch().prepare(pat, c);
            long prep = c.preprocessing();
            p.findAll(text);
            assertTrue(c.search() <= 2L * text.length, "busca KMP > 2n");
            assertTrue(prep <= 2L * pat.length, "pré-processamento KMP > 2m");
        }
    }

    // ---- reuso e independência entre textos ----

    public void testReutilizacaoDoPadraoNaoVazaEstadoEntreTextos() {
        for (SearchAlgorithm a : ALGOS) {
            PreparedPattern p = a.prepare(cp("ABAB"), new ComparisonCounter());
            // "AB" no fim de um texto e "AB" no início do outro NÃO formam ocorrência
            assertArrayEquals(new int[0], p.findAll(cp("xxAB")));
            assertArrayEquals(new int[0], p.findAll(cp("ABxx")));
            assertArrayEquals(new int[]{1}, p.findAll(cp("xABAB")));
        }
    }

    // ---- equivalência com um oráculo (String.indexOf só é usado aqui, nos testes) ----

    public void testEquivalenciaComOraculoEmTextosAleatorios() {
        Random rnd = new Random(2026);
        for (int iter = 0; iter < 4000; iter++) {
            int alphabet = 2 + rnd.nextInt(3);
            String text = randomString(rnd, alphabet, rnd.nextInt(200));
            String pattern;
            if (!text.isEmpty() && rnd.nextBoolean()) {
                int from = rnd.nextInt(text.length());
                int len = 1 + rnd.nextInt(Math.min(8, text.length() - from));
                pattern = text.substring(from, from + len);
            } else {
                pattern = randomString(rnd, alphabet, 1 + rnd.nextInt(8));
            }
            int[] expected = oracle(pattern, text);
            for (SearchAlgorithm a : ALGOS) {
                assertArrayEquals(expected, find(a, pattern, text), a.name() + " texto=" + text + " padrão=" + pattern);
            }
        }
    }

    private static int[] oracle(String pattern, String text) {
        IntList l = new IntList();
        int from = 0;
        while (true) {
            int idx = text.indexOf(pattern, from);
            if (idx < 0) {
                break;
            }
            l.add(idx);
            from = idx + 1;
        }
        return l.toArray();
    }

    private static String randomString(Random rnd, int alphabet, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) {
            sb.append((char) ('a' + rnd.nextInt(alphabet)));
        }
        return sb.toString();
    }

    private static int[] randomText(Random rnd, int alphabet, int maxLen) {
        return cp(randomString(rnd, alphabet, rnd.nextInt(maxLen + 1)));
    }
}
