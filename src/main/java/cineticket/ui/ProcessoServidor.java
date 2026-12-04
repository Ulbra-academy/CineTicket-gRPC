package cineticket.ui;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Um processo filho (servidor de cinema ou Serviço de Nomes) iniciado pela interface.
 * Comandos vão para o stdin (os mesmos do ServerConsole); a saída do processo vai para
 * o log com o rótulo da porta. derrubar() mata o processo sem aviso (queda simulada).
 */
public class ProcessoServidor {

    public static final String CLASSE_SERVIDOR = "cineticket.server.CinemaServer";
    public static final String CLASSE_NOMES = "cineticket.nameservice.NameServiceServer";
    public static final String REDIS_PADRAO = "localhost:6379";
    private static final int PORTA_NOMES = 50050;

    private final String rotulo;
    private final List<String> comando;
    private Process processo;
    private PrintWriter entrada;

    public ProcessoServidor(String rotulo, List<String> comando) {
        this.rotulo = rotulo;
        this.comando = new ArrayList<>(comando);
    }

    /** Servidor de cinema na porta dada; redis null = modo Local. */
    public static ProcessoServidor servidor(int porta, String redis, String classPath) {
        List<String> argumentos = new ArrayList<>();
        argumentos.add(String.valueOf(porta));
        if (redis != null) {
            argumentos.add("--redis");
            argumentos.add(redis);
        }
        return new ProcessoServidor(String.valueOf(porta),
                montarComando(classPath, CLASSE_SERVIDOR, argumentos));
    }

    public static ProcessoServidor nomes(String classPath) {
        return new ProcessoServidor("nomes",
                montarComando(classPath, CLASSE_NOMES, List.of(String.valueOf(PORTA_NOMES))));
    }

    /** Linha de comando: java -Xmx64m -cp <classpath> <classe> <argumentos>. Só monta a lista. */
    public static List<String> montarComando(String classPath, String classe, List<String> argumentos) {
        String java = new File(new File(System.getProperty("java.home"), "bin"), "java").getPath();
        List<String> linha = new ArrayList<>(List.of(java, "-Xmx64m", "-Dstdout.encoding=UTF-8",
                "-cp", classPath, classe));
        linha.addAll(argumentos);
        return linha;
    }

    public List<String> comando() {
        return List.copyOf(comando);
    }

    public String rotulo() {
        return rotulo;
    }

    public void iniciar() throws IOException {
        processo = new ProcessBuilder(comando).redirectErrorStream(true).start();
        entrada = new PrintWriter(new OutputStreamWriter(processo.getOutputStream(), StandardCharsets.UTF_8), true);
        Process p = processo;
        Thread leitor = new Thread(() -> lerSaida(p), "saida-" + rotulo);
        leitor.setDaemon(true);
        leitor.start();
    }

    private void lerSaida(Process p) {
        try (BufferedReader leitura = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String linha;
            while ((linha = leitura.readLine()) != null) {
                System.out.println(rotular(rotulo, linha));
            }
        } catch (IOException e) {
            // stream fechado: o processo terminou
        }
        System.out.println("[" + rotulo + "] processo terminou");
    }

    /**
     * Prefixa a linha com o rótulo do processo, sem repetir: o servidor já escreve
     * "[50051] RESERVADO ...", e "[50051] [50051] RESERVADO" só poluiria o log.
     */
    static String rotular(String rotulo, String linha) {
        String prefixo = "[" + rotulo + "]";
        if (linha.regionMatches(true, 0, prefixo, 0, prefixo.length())) {
            return linha;
        }
        return prefixo + " " + linha;
    }

    public boolean viva() {
        return processo != null && processo.isAlive();
    }

    /** Envia um comando ao stdin do processo. Devolve false se o processo não está vivo. */
    public boolean enviar(String texto) {
        if (!viva()) {
            return false;
        }
        entrada.println(texto);
        return !entrada.checkError();
    }

    /** Queda sem aviso: morre na hora, sem remover o registro no Serviço de Nomes. */
    public void derrubar() {
        if (processo != null) {
            processo.destroyForcibly();
        }
    }

    /** Encerramento normal: manda "sair" e espera 2 s; se não sair, derruba. */
    public void encerrar() {
        if (!viva()) {
            return;
        }
        entrada.println("sair");
        try {
            if (!processo.waitFor(2, TimeUnit.SECONDS)) {
                processo.destroyForcibly();
            }
        } catch (InterruptedException e) {
            processo.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }
}
