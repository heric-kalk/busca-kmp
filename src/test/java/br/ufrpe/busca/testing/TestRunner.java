package br.ufrpe.busca.testing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Executa todos os métodos públicos {@code test*} das classes de teste, cada um em uma instância nova.
 * Código de saída 0 se tudo passar, 1 caso contrário.
 */
public final class TestRunner {

    private static final String[] DEFAULT_CLASSES = {
            "br.ufrpe.busca.algo.AlgorithmsTest",
            "br.ufrpe.busca.corpus.CorpusTest",
            "br.ufrpe.busca.engine.EngineTest",
    };

    public static void main(String[] args) throws Exception {
        String[] classes = args.length > 0 ? args : DEFAULT_CLASSES;
        int passed = 0;
        int failed = 0;
        try {
            for (String className : classes) {
                Class<?> c = Class.forName(className);
                Method[] methods = Arrays.stream(c.getMethods())
                        .filter(m -> m.getName().startsWith("test") && m.getParameterCount() == 0)
                        .sorted(Comparator.comparing(Method::getName))
                        .toArray(Method[]::new);
                for (Method m : methods) {
                    String name = c.getSimpleName() + "." + m.getName();
                    try {
                        m.invoke(c.getDeclaredConstructor().newInstance());
                        System.out.println("PASS  " + name);
                        passed++;
                    } catch (InvocationTargetException e) {
                        System.out.println("FAIL  " + name + " -> " + e.getCause());
                        failed++;
                    }
                }
            }
        } finally {
            TestSupport.cleanup();
        }
        System.out.println();
        System.out.println(passed + " testes passaram, " + failed + " falharam");
        System.exit(failed == 0 ? 0 : 1);
    }
}
