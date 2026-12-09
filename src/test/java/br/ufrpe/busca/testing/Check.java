package br.ufrpe.busca.testing;

import java.util.Arrays;
import java.util.Objects;

/** Asserções mínimas (o projeto não depende de bibliotecas externas de teste). */
public final class Check {
    private Check() {
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }

    public static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("esperado <" + expected + "> mas foi <" + actual + ">");
        }
    }

    public static void assertEquals(Object expected, Object actual, String message) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": esperado <" + expected + "> mas foi <" + actual + ">");
        }
    }

    public static void assertArrayEquals(int[] expected, int[] actual) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError("esperado " + Arrays.toString(expected) + " mas foi " + Arrays.toString(actual));
        }
    }

    public static void assertArrayEquals(int[] expected, int[] actual, String message) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError(message + ": esperado " + Arrays.toString(expected) + " mas foi "
                    + Arrays.toString(actual));
        }
    }

    public static <T extends Throwable> T assertThrows(Class<T> type, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
            throw new AssertionError("esperada exceção " + type.getSimpleName() + " mas foi " + t, t);
        }
        throw new AssertionError("esperada exceção " + type.getSimpleName() + ", nada foi lançado");
    }
}
