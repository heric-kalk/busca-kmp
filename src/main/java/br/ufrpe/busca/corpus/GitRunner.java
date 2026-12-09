package br.ufrpe.busca.corpus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Execução de comandos Git como processos externos (sem shell, argumentos como vetor). Só são usados
 * subcomandos que não executam código do repositório: clone, init, fetch, checkout, rev-parse, ls-files.
 * A classe é não-final para que os testes possam substituí-la por um dublê.
 */
public class GitRunner {

    public record Result(int exitCode, byte[] stdout, String stderr) {
        public String stdoutText() {
            return new String(stdout, StandardCharsets.UTF_8);
        }

        public boolean ok() {
            return exitCode == 0;
        }
    }

    private final Duration timeout;

    public GitRunner() {
        this(Duration.ofMinutes(10));
    }

    public GitRunner(Duration timeout) {
        this.timeout = timeout;
    }

    /** Executa {@code git args...} em {@code dir} (ou no diretório atual, se nulo). */
    public Result run(Path dir, String... args) {
        List<String> cmd = new ArrayList<>();
        cmd.add("git");
        // Endurecimento: somente https; nada de file://, ext:: etc.
        cmd.add("-c");
        cmd.add("protocol.allow=never");
        cmd.add("-c");
        cmd.add("protocol.https.allow=always");
        cmd.addAll(List.of(args));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        if (dir != null) {
            pb.directory(dir.toFile());
        }
        pb.environment().put("GIT_TERMINAL_PROMPT", "0");
        pb.environment().put("LC_ALL", "C");
        try {
            Process proc = pb.start();
            proc.getOutputStream().close();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            Thread drain = new Thread(() -> copy(proc.getErrorStream(), err), "git-stderr");
            drain.setDaemon(true);
            drain.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thread outDrain = new Thread(() -> copy(proc.getInputStream(), out), "git-stdout");
            outDrain.setDaemon(true);
            outDrain.start();
            if (!proc.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                proc.destroyForcibly();
                throw new BuscaException("tempo esgotado ao executar: git " + String.join(" ", args));
            }
            outDrain.join();
            drain.join();
            return new Result(proc.exitValue(), out.toByteArray(), err.toString(StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            throw new BuscaException("não foi possível executar o git (ele está instalado?): " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BuscaException("execução do git interrompida", e);
        }
    }

    /** Como {@link #run}, mas lança {@link BuscaException} se o código de saída não for zero. */
    public Result runChecked(Path dir, String... args) {
        Result r = run(dir, args);
        if (!r.ok()) {
            String detail = r.stderr().isEmpty() ? "código de saída " + r.exitCode() : r.stderr();
            throw new BuscaException("git " + args[0] + " falhou: " + detail);
        }
        return r;
    }

    private static void copy(InputStream in, ByteArrayOutputStream out) {
        try {
            in.transferTo(out);
        } catch (IOException ignored) {
            // processo encerrado
        }
    }
}
