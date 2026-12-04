package cineticket.ui;

import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Interface Swing do CineTicket: sobe o Serviço de Nomes e os servidores como processos
 * filhos e mostra cluster, assentos, concorrência e log.
 * Uso: CineTicketApp [--redis [host:porta]]  (sem --redis: modo Local)
 */
public class CineTicketApp {

    /** Abaixo disso as barras de controles não cabem; a janela não deixa diminuir mais. */
    static final Dimension TAMANHO_MINIMO = new Dimension(1200, 800);

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Tema.aplicar();
            PainelLog log = new PainelLog();
            System.setOut(log.saidaDoConsole(System.out));
            GerenciadorCluster cluster = criarCluster(args);
            Runtime.getRuntime().addShutdownHook(new Thread(cluster::encerrarTudo));
            JFrame janela = criarJanela(cluster, log, () -> System.exit(0));
            janela.setVisible(true);
            iniciarCluster(cluster);
        });
    }

    /**
     * Monta a janela (sem mostrar). Ao fechar, encerra os processos filhos fora da EDT
     * e depois roda depoisDeFechar (no main: System.exit; no teste: só avisa).
     */
    static JFrame criarJanela(GerenciadorCluster cluster, PainelLog log, Runnable depoisDeFechar) {
        JFrame janela = new JFrame("CineTicket gRPC");
        janela.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        janela.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                janela.setTitle("CineTicket gRPC: encerrando os processos...");
                // encerrarTudo espera os processos: fora da EDT para a janela não travar
                new Thread(() -> {
                    cluster.encerrarTudo();
                    SwingUtilities.invokeLater(janela::dispose);
                    depoisDeFechar.run();
                }).start();
            }
        });

        JPanel centro = new JPanel(new GridLayout(2, 2, 8, 8));
        centro.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        centro.add(new PainelCluster(cluster));
        centro.add(new PainelAssentos(cluster));
        centro.add(new PainelConcorrencia(cluster));
        centro.add(log);
        janela.setContentPane(centro);
        janela.setMinimumSize(TAMANHO_MINIMO);
        janela.setSize(1280, 860);
        janela.setLocationRelativeTo(null);
        return janela;
    }

    static void iniciarCluster(GerenciadorCluster cluster) {
        System.out.println("Subindo o cluster (" + (cluster.modoRedis() ? "Redis " + cluster.redis() : "Local")
                + ")...");
        Apoio.executar(() -> {
            cluster.iniciarPadrao();
            return null;
        }, x -> System.out.println("Cluster no ar: nomes 50050, servidores 50051 e 50052"));
    }

    /** "--redis" sem valor usa localhost:6379. Sem a opção, o modo inicial é Local. */
    static GerenciadorCluster criarCluster(String[] args) {
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--redis")) {
                boolean temValor = i + 1 < args.length && !args[i + 1].startsWith("--");
                String endereco = temValor ? args[i + 1] : ProcessoServidor.REDIS_PADRAO;
                return new GerenciadorCluster(endereco, true);
            }
        }
        return new GerenciadorCluster(ProcessoServidor.REDIS_PADRAO, false);
    }
}
