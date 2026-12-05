package cineticket.ui;

import cineticket.client.ServerConnection;
import io.grpc.StatusRuntimeException;
import io.grpc.health.v1.HealthCheckRequest;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/** Tabela dos servidores (porta, processo, saúde, modo) e os botões de controle. */
public class PainelCluster extends JPanel {

    private final GerenciadorCluster cluster;
    private final DefaultTableModel tabela = new DefaultTableModel(
            new Object[]{"Porta", "Processo", "Saúde", "Modo"}, 0) {
        @Override
        public boolean isCellEditable(int linha, int coluna) {
            return false;
        }
    };
    private final JTable grade = new JTable(tabela);
    private final JComboBox<String> modo = new JComboBox<>(new String[]{"Local", "Redis"});
    private final JSpinner novaPorta = new JSpinner(new SpinnerNumberModel(50053, 1024, 65535, 1));
    private final JLabel aviso = new JLabel(" ");
    private final JLabel redis = new JLabel(" ");
    private final JLabel selecao = new JLabel("nenhum");
    private final Timer relogio = new Timer(3000, e -> atualizar());

    /** Dados lidos fora da EDT: linhas da tabela e se o Redis responde. */
    private record Foto(List<Object[]> linhas, boolean redisNoAr) {
    }

    public PainelCluster(GerenciadorCluster cluster) {
        super(new BorderLayout(6, 6));
        this.cluster = cluster;
        setBorder(Apoio.moldura("Cluster"));
        modo.setName("modo");
        novaPorta.setName("novaPorta");
        novaPorta.setEditor(new JSpinner.NumberEditor(novaPorta, "#"));
        grade.setName("servidores");
        Apoio.cabecalhoEscuro(grade);
        grade.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        grade.getSelectionModel().addListSelectionListener(e -> mostrarSelecao());
        modo.setSelectedIndex(cluster.modoRedis() ? 1 : 0);
        selecao.setForeground(Tema.SELECAO);

        JPanel acoes = Apoio.linha();
        for (String comando : new String[]{"off", "on", "lento", "normal", "sair"}) {
            acoes.add(Apoio.botao(comando, e -> enviar(comando)));
        }
        acoes.add(Apoio.botao("Derrubar", e -> derrubar()));
        acoes.add(Apoio.botao("Reiniciar", e -> reiniciar()));

        JPanel topo = Apoio.pilha(
                Apoio.linha(new JLabel("Modo:"), modo, Apoio.botao("Aplicar modo", e -> aplicarModo()), redis),
                Apoio.linha(new JLabel("Servidor selecionado na tabela:"), selecao),
                acoes,
                Apoio.linha(new JLabel("Nova porta:"), novaPorta, Apoio.botao("Adicionar", e -> adicionar()),
                        Apoio.botao("Atualizar lista", e -> atualizar())));
        add(topo, BorderLayout.NORTH);
        add(new JScrollPane(grade), BorderLayout.CENTER);
        add(aviso, BorderLayout.SOUTH);

        cluster.ouvir(this::atualizar);
        cluster.ouvir(this::atualizarAviso);
        atualizarAviso();
        atualizar();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        relogio.start();
    }

    @Override
    public void removeNotify() {
        relogio.stop();
        super.removeNotify();
    }

    /** Relê processos e saúde em worker; a tabela é preenchida na EDT. */
    void atualizar() {
        Apoio.executar(() -> new Foto(linhas(), GerenciadorCluster.redisNoAr(cluster.redis())), this::mostrar);
    }

    private List<Object[]> linhas() {
        List<Object[]> linhas = new ArrayList<>();
        for (int porta : cluster.portas()) {
            boolean viva = cluster.viva(porta);
            String saude = viva ? saude(cluster.conexao(porta)) : "-";
            linhas.add(new Object[]{porta, viva ? "rodando" : "parado", saude,
                    cluster.modoRedis() ? "Redis" : "Local"});
        }
        return linhas;
    }

    private String saude(ServerConnection conexao) {
        try {
            return conexao.saude()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .check(HealthCheckRequest.getDefaultInstance())
                    .getStatus().name();
        } catch (StatusRuntimeException e) {
            return e.getStatus().getCode().name();
        }
    }

    private void mostrar(Foto foto) {
        Integer selecionada = portaSelecionada();
        tabela.setRowCount(0);
        for (Object[] linha : foto.linhas()) {
            tabela.addRow(linha);
        }
        for (int i = 0; selecionada != null && i < tabela.getRowCount(); i++) {
            if (selecionada.equals(tabela.getValueAt(i, 0))) {
                grade.setRowSelectionInterval(i, i);
            }
        }
        redis.setText(foto.redisNoAr() ? "Redis no ar (" + cluster.redis() + ")" : "Redis fora do ar");
        redis.setForeground(foto.redisNoAr() ? Tema.OK : Tema.ERRO);
    }

    private void mostrarSelecao() {
        Integer porta = portaSelecionada();
        if (porta != null) {
            selecao.setText(String.valueOf(porta));
        }
    }

    private void atualizarAviso() {
        boolean redisAtivo = cluster.modoRedis();
        aviso.setText(redisAtivo ? "Modo Redis: estado central, cada assento é vendido uma vez no cluster."
                : GerenciadorCluster.AVISO_LOCAL);
        aviso.setForeground(redisAtivo ? Tema.OK : Tema.ERRO);
    }

    private Integer portaSelecionada() {
        int linha = grade.getSelectedRow();
        return linha < 0 ? null : (Integer) tabela.getValueAt(linha, 0);
    }

    private void enviar(String comando) {
        Integer porta = portaSelecionada();
        if (porta == null) {
            System.out.println("Selecione um servidor na tabela.");
            return;
        }
        Apoio.executar(() -> cluster.enviar(porta, comando), ok -> {
            System.out.println(ok ? "[" + porta + "] comando '" + comando + "' enviado"
                    : "[" + porta + "] processo parado, '" + comando + "' ignorado");
            atualizar();
        });
    }

    private void derrubar() {
        Integer porta = portaSelecionada();
        if (porta == null) {
            System.out.println("Selecione um servidor na tabela.");
            return;
        }
        Apoio.executar(() -> {
            cluster.derrubar(porta);
            return null;
        }, x -> System.out.println("[" + porta + "] derrubado sem aviso (destroyForcibly)"));
    }

    /** Sobe de novo o servidor selecionado, se o processo estiver parado (depois de Derrubar ou sair). */
    private void reiniciar() {
        Integer porta = portaSelecionada();
        if (porta == null) {
            System.out.println("Selecione um servidor na tabela.");
            return;
        }
        Apoio.executar(() -> {
            if (cluster.viva(porta)) {
                return false;
            }
            cluster.adicionarServidor(porta);
            return true;
        }, reiniciou -> System.out.println(reiniciou
                ? "[" + porta + "] reiniciado"
                : "[" + porta + "] já está rodando, nada a reiniciar"));
    }

    private void adicionar() {
        int porta = (Integer) novaPorta.getValue();
        Apoio.executar(() -> {
            cluster.adicionarServidor(porta);
            return null;
        }, x -> System.out.println("Servidor adicionado na porta " + porta));
    }

    private void aplicarModo() {
        boolean redisNovo = modo.getSelectedIndex() == 1;
        System.out.println("Trocando para o modo " + (redisNovo ? "Redis" : "Local") + "...");
        Apoio.executar(() -> {
            cluster.alternarModo(redisNovo);
            return null;
        }, x -> System.out.println("Modo " + (redisNovo ? "Redis" : "Local")
                + " aplicado: servidores reiniciados"));
    }
}
