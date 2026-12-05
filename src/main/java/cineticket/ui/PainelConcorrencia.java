package cineticket.ui;

import cineticket.client.ConcurrencyTester;
import cineticket.client.ResultadoReserva;
import cineticket.client.ServerConnection;
import cineticket.client.VerificadorDeVendas;
import cineticket.grpc.SessaoRequest;
import io.grpc.StatusRuntimeException;
import java.awt.BorderLayout;
import java.awt.Font;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;

/**
 * Teste de concorrência na tela: cada chamada com o servidor que atendeu, e o veredito
 * do VerificadorDeVendas (vermelho se houve VENDA DUPLA, verde se estiver OK).
 */
public class PainelConcorrencia extends JPanel {

    private final GerenciadorCluster cluster;
    private final JSpinner threads = new JSpinner(new SpinnerNumberModel(20, 2, 200, 1));
    private final JTextField assento = new JTextField("A1", 4);
    private final JComboBox<String> tipo = new JComboBox<>(new String[]{"mesmo assento", "assentos diferentes"});
    private final JCheckBox sessaoNova = new JCheckBox("sessão nova a cada disparo", true);
    private final DefaultTableModel tabela = new DefaultTableModel(
            new Object[]{"Cliente", "Assento", "Servidor", "Resultado", "ms"}, 0) {
        @Override
        public boolean isCellEditable(int linha, int coluna) {
            return false;
        }
    };
    private final JTable grade = new JTable(tabela);
    private final JLabel veredito = new JLabel("Dispare o teste.");
    private final JTextArea resumo = new JTextArea(3, 30);
    private final JButton disparar = Apoio.botao("Disparar", e -> disparar());

    /** Resultado do disparo, calculado fora da EDT. */
    private record Relatorio(List<ResultadoReserva> resultados, String veredito, boolean vendaDupla,
                             String resumo) {
    }

    public PainelConcorrencia(GerenciadorCluster cluster) {
        super(new BorderLayout(6, 6));
        this.cluster = cluster;
        setBorder(Apoio.moldura("Concorrência"));
        veredito.setName("veredito");
        grade.setName("chamadas");
        Apoio.cabecalhoEscuro(grade);
        veredito.setFont(veredito.getFont().deriveFont(Font.BOLD, 14f));
        resumo.setEditable(false);
        resumo.setBackground(Tema.FUNDO_TEXTO);
        resumo.setForeground(Tema.TEXTO);
        int[] larguras = {70, 50, 110, 240, 40};
        for (int i = 0; i < larguras.length; i++) {
            grade.getColumnModel().getColumn(i).setPreferredWidth(larguras[i]);
        }

        JPanel topo = Apoio.pilha(
                Apoio.linha(new JLabel("Threads:"), threads, new JLabel("Assento:"), assento, tipo),
                Apoio.linha(sessaoNova, disparar, Apoio.botao("Limpar resultados", e -> limpar())));
        JPanel sul = new JPanel(new BorderLayout(4, 4));
        sul.add(veredito, BorderLayout.NORTH);
        sul.add(new JScrollPane(resumo), BorderLayout.CENTER);
        add(topo, BorderLayout.NORTH);
        add(new JScrollPane(grade), BorderLayout.CENTER);
        add(sul, BorderLayout.SOUTH);
    }

    /** Esvazia a tabela de chamadas, o veredito e o resumo do último teste. */
    private void limpar() {
        tabela.setRowCount(0);
        veredito.setText("Dispare o teste.");
        veredito.setForeground(Tema.TEXTO);
        resumo.setText("");
    }

    private void disparar() {
        int n = (Integer) threads.getValue();
        String alvo = assento.getText().trim().toUpperCase();
        boolean mesmo = tipo.getSelectedIndex() == 0;
        String sessao = sessaoNova.isSelected() ? "ui-" + System.currentTimeMillis() : PainelAssentos.SESSAO;
        veredito.setText("Disparando " + n + " reservas...");
        veredito.setForeground(Tema.TEXTO);
        disparar.setEnabled(false);
        Apoio.executar(() -> rodar(n, alvo, mesmo, sessao), this::mostrar, erro -> {
            disparar.setEnabled(true);
            veredito.setText("Erro no disparo: " + erro.getMessage());
            veredito.setForeground(Tema.ERRO);
        });
    }

    private Relatorio rodar(int n, String alvo, boolean mesmo, String sessao) {
        ConcurrencyTester teste = new ConcurrencyTester(cluster.balanceador());
        if (mesmo) {
            teste.testarMesmoAssento(sessao, alvo, n);
        } else {
            teste.testarAssentosDiferentes(sessao, n);
        }
        List<ResultadoReserva> resultados = teste.resultados();
        VerificadorDeVendas vendas = new VerificadorDeVendas(resultados);
        String texto = vendas.veredito();
        if (vendas.houveVendaDupla() && !cluster.modoRedis()) {
            texto += "\nModo LOCAL: cada servidor vendeu o próprio assento, sem estado compartilhado.";
        }
        String resumo = resumoDoTeste(resultados, mesmo ? alvo : null, sessao);
        return new Relatorio(resultados, texto, vendas.houveVendaDupla(), resumo);
    }

    private String resumoDoTeste(List<ResultadoReserva> resultados, String alvo, String sessao) {
        Map<String, Integer> porServidor = new LinkedHashMap<>();
        for (ResultadoReserva r : resultados) {
            porServidor.merge(r.servidor(), 1, Integer::sum);
        }
        StringBuilder texto = new StringBuilder("Sessão " + sessao + ". Chamadas por servidor:");
        porServidor.forEach((servidor, qtd) -> texto.append("\n  ").append(servidor).append(": ").append(qtd));
        if (alvo != null) {
            texto.append("\nConferência com ListarAssentos de cada servidor (").append(alvo).append("):");
            for (int porta : cluster.portas()) {
                texto.append("\n  ").append(porta).append(" vê: ").append(verAssento(porta, sessao, alvo));
            }
        }
        return texto.toString();
    }

    private String verAssento(int porta, String sessao, String assento) {
        if (!cluster.viva(porta)) {
            return "processo parado";
        }
        try {
            return cluster.conexao(porta).cinema()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .listarAssentos(SessaoRequest.newBuilder().setSessao(sessao).build())
                    .getAssentosOrDefault(assento, "?");
        } catch (StatusRuntimeException e) {
            return e.getStatus().getCode().name();
        }
    }

    private void mostrar(Relatorio r) {
        disparar.setEnabled(true);
        tabela.setRowCount(0);
        for (ResultadoReserva x : r.resultados()) {
            String resultado = x.codigo().equals(ResultadoReserva.CODIGO_OK)
                    ? (x.sucesso() ? "vendido" : "recusado") : x.codigo();
            tabela.addRow(new Object[]{x.cliente(), x.assento(), x.servidor(),
                    resultado + ": " + x.mensagem(), x.tempoMs()});
        }
        veredito.setText("<html>" + r.veredito().replace("\n", "<br>") + "</html>");
        if (r.vendaDupla()) {
            veredito.setForeground(Tema.ERRO);
        } else {
            veredito.setForeground(r.veredito().startsWith("OK") ? Tema.OK : Tema.TEXTO);
        }
        resumo.setText(r.resumo());
        resumo.setCaretPosition(0);
    }
}
