package cineticket.ui;

import cineticket.client.LoadBalancer;
import cineticket.client.ServerConnection;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;

/**
 * Dono dos processos do cluster: Serviço de Nomes (50050) e servidores de cinema.
 * Os métodos rodam em worker threads (nunca na EDT); os avisos de mudança vão para a EDT.
 */
public class GerenciadorCluster {

    public static final String AVISO_LOCAL = "MODO LOCAL: cada servidor tem estado próprio. "
            + "Venda dupla entre instâncias é esperada.";
    private static final int PORTA_NOMES = 50050;
    private static final String CLASSPATH = System.getProperty("java.class.path");

    private final String redis;
    private volatile boolean modoRedis;
    private ProcessoServidor nomes;
    private final Map<Integer, ProcessoServidor> servidores = new LinkedHashMap<>();
    private final Map<Integer, ServerConnection> conexoes = new LinkedHashMap<>();
    private final List<Runnable> ouvintes = new ArrayList<>();
    private LoadBalancer balanceador;

    public GerenciadorCluster(String redis, boolean modoRedis) {
        this.redis = redis;
        this.modoRedis = modoRedis;
    }

    public String redis() {
        return redis;
    }

    public boolean modoRedis() {
        return modoRedis;
    }

    /** Ouvinte chamado na EDT quando o cluster muda (servidor adicionado, modo trocado...). */
    public synchronized void ouvir(Runnable ouvinte) {
        ouvintes.add(ouvinte);
    }

    private void avisar() {
        for (Runnable ouvinte : new ArrayList<>(ouvintes)) {
            SwingUtilities.invokeLater(ouvinte);
        }
    }

    /** Sobe o Serviço de Nomes e os servidores 50051 e 50052. */
    public synchronized void iniciarPadrao() throws IOException, InterruptedException {
        if (nomes == null || !nomes.viva()) {
            nomes = ProcessoServidor.nomes(CLASSPATH);
            nomes.iniciar();
            // os servidores se registram ao subir: o Serviço de Nomes precisa estar de pé antes
            Thread.sleep(1500);
        }
        for (int porta : new int[]{50051, 50052}) {
            if (!viva(porta)) {
                iniciarServidor(porta);
            }
        }
        reconstruirBalanceador();
        avisar();
    }

    public synchronized void adicionarServidor(int porta) throws IOException {
        if (porta == PORTA_NOMES || viva(porta)) {
            throw new IllegalStateException("já existe um processo rodando na porta " + porta);
        }
        iniciarServidor(porta);
        reconstruirBalanceador();
        avisar();
    }

    /** Queda sem aviso (destroyForcibly). */
    public synchronized void derrubar(int porta) {
        ProcessoServidor processo = servidores.get(porta);
        if (processo != null) {
            processo.derrubar();
        }
        avisar();
    }

    /** Envia um comando do ServerConsole ("off", "on", "lento", "normal", "sair") ao servidor. */
    public synchronized boolean enviar(int porta, String comando) {
        ProcessoServidor processo = servidores.get(porta);
        return processo != null && processo.enviar(comando);
    }

    public synchronized boolean viva(int porta) {
        ProcessoServidor processo = servidores.get(porta);
        return processo != null && processo.viva();
    }

    public synchronized List<Integer> portas() {
        return new ArrayList<>(servidores.keySet());
    }

    /** Conexão reutilizável com o servidor da porta (criada uma vez). */
    public synchronized ServerConnection conexao(int porta) {
        return conexoes.computeIfAbsent(porta, p -> new ServerConnection("localhost", p));
    }

    public synchronized LoadBalancer balanceador() {
        if (balanceador == null) {
            reconstruirBalanceador();
        }
        return balanceador;
    }

    private void reconstruirBalanceador() {
        List<ServerConnection> lista = new ArrayList<>();
        for (int porta : servidores.keySet()) {
            lista.add(conexao(porta));
        }
        balanceador = new LoadBalancer(lista);
    }

    /** Troca Local/Redis: encerra os servidores (sair) e sobe de novo nas mesmas portas. */
    public synchronized void alternarModo(boolean novoRedis) throws IOException {
        if (novoRedis && !redisNoAr(redis)) {
            throw new IllegalStateException("Redis fora do ar em " + redis
                    + " (rode: docker start cineticket-redis)");
        }
        List<Integer> portas = new ArrayList<>(servidores.keySet());
        for (ProcessoServidor processo : servidores.values()) {
            processo.encerrar();
        }
        servidores.clear();
        modoRedis = novoRedis;
        for (int porta : portas) {
            iniciarServidor(porta);
        }
        reconstruirBalanceador();
        avisar();
    }

    private void iniciarServidor(int porta) throws IOException {
        ProcessoServidor processo = ProcessoServidor.servidor(porta, modoRedis ? redis : null, CLASSPATH);
        processo.iniciar();
        servidores.put(porta, processo);
    }

    /** Encerramento normal de tudo (fechar a janela ou Ctrl+C). Chamar de novo não faz nada. */
    public synchronized void encerrarTudo() {
        for (ProcessoServidor processo : servidores.values()) {
            processo.encerrar();
        }
        servidores.clear();
        if (nomes != null) {
            nomes.derrubar();
            nomes = null;
        }
        for (ServerConnection conexao : conexoes.values()) {
            conexao.fechar();
        }
        conexoes.clear();
        balanceador = null;
    }

    /** Testa se há algo escutando no endereço "host:porta" (ex.: localhost:6379). */
    public static boolean redisNoAr(String endereco) {
        String[] partes = endereco.split(":");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(partes[0], Integer.parseInt(partes[1])), 1000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
