package cineticket.ui;

import cineticket.client.CinemaClient;
import cineticket.client.ConcurrencyTester;
import cineticket.client.ServerConnection;
import cineticket.grpc.AssentosReply;
import cineticket.grpc.SessaoRequest;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ItemEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicButtonUI;

/**
 * Grade de assentos da sessão. A visão vem do round-robin (um servidor diferente a cada
 * leitura) ou de um servidor fixo: em modo Local, as visões podem divergir.
 */
public class PainelAssentos extends JPanel {

    static final String SESSAO = "sessao-1";
    private static final String ROUND_ROBIN = "round-robin";

    private final GerenciadorCluster cluster;
    private final JComboBox<String> origem = new JComboBox<>();
    private final JButton[] botoes = new JButton[ConcurrencyTester.TOTAL_ASSENTOS];
    private final JLabel selecao = new JLabel("nenhum");
    private final JLabel vista = new JLabel(" ");
    private final JTextField cliente = new JTextField("interface", 8);
    private final Timer relogio = new Timer(3000, e -> atualizar());
    private String assentoSelecionado;
    private boolean montandoOrigens;

    /** Leitura de um servidor: assento -> dono, quem respondeu e as portas do cluster. */
    private record Vista(Map<String, String> assentos, String servidor, List<Integer> portas) {
    }

    public PainelAssentos(GerenciadorCluster cluster) {
        super(new BorderLayout(6, 6));
        this.cluster = cluster;
        setBorder(Apoio.moldura("Assentos da " + SESSAO + "  (verde = livre, vermelho = vendido)"));
        origem.setName("visao");
        vista.setName("vistoPor");
        selecao.setForeground(Tema.SELECAO);

        JPanel grade = new JPanel(new GridLayout(5, 8, 4, 4));
        for (int i = 0; i < botoes.length; i++) {
            String nome = ConcurrencyTester.assento(i);
            botoes[i] = Apoio.botaoSimples(nome, e -> selecionar(nome));
            // BasicButtonUI: o Nimbus ignora a cor de fundo; aqui o verde/vermelho aparece sólido
            botoes[i].setUI(new BasicButtonUI());
            botoes[i].setOpaque(true);
            botoes[i].setFont(botoes[i].getFont().deriveFont(Font.BOLD));
            botoes[i].setForeground(Color.WHITE);
            botoes[i].setBackground(Tema.FUNDO_TEXTO);
            botoes[i].setFocusPainted(false);
            grade.add(botoes[i]);
        }
        marcarSelecionado();
        origem.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED && !montandoOrigens) {
                atualizar();
            }
        });

        JPanel sul = Apoio.pilha(
                Apoio.linha(new JLabel("Cliente:"), cliente, new JLabel("Assento selecionado:"), selecao),
                Apoio.linha(Apoio.botao("Reservar selecionado", e -> reservarSelecionado()),
                        Apoio.botao("6 seguidas", e -> seguidas()),
                        Apoio.botao("Atualizar", e -> atualizar())));
        add(Apoio.linha(new JLabel("Visão:"), origem, vista), BorderLayout.NORTH);
        add(grade, BorderLayout.CENTER);
        add(sul, BorderLayout.SOUTH);

        cluster.ouvir(this::atualizar);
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

    private void selecionar(String nome) {
        assentoSelecionado = nome;
        selecao.setText(nome);
        marcarSelecionado();
    }

    private void marcarSelecionado() {
        for (JButton botao : botoes) {
            boolean escolhido = botao.getText().equals(assentoSelecionado);
            botao.setBorder(escolhido ? BorderFactory.createLineBorder(Tema.SELECAO, 3)
                    : BorderFactory.createEmptyBorder(3, 3, 3, 3));
        }
    }

    /**
     * Lê a grade em worker: round-robin, ou o servidor escolhido no combo. Erro de leitura
     * vai para o rótulo "visto por", não para o log (a leitura se repete a cada 3 s).
     */
    void atualizar() {
        String escolha = (String) origem.getSelectedItem();
        Apoio.executar(() -> ler(escolha), this::mostrar, erro -> {
            vista.setText("sem leitura: " + erro.getMessage());
            vista.setForeground(Tema.ERRO);
        });
    }

    private Vista ler(String escolha) {
        boolean roundRobin = escolha == null || escolha.equals(ROUND_ROBIN);
        ServerConnection alvo = roundRobin
                ? cluster.balanceador().proximoServidorSaudavel()
                : cluster.conexao(Integer.parseInt(escolha));
        if (alvo == null) {
            throw new IllegalStateException(CinemaClient.SEM_SERVIDOR);
        }
        AssentosReply resposta = alvo.cinema()
                .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                .listarAssentos(SessaoRequest.newBuilder().setSessao(SESSAO).build());
        return new Vista(new HashMap<>(resposta.getAssentosMap()), resposta.getServidor(), cluster.portas());
    }

    private void mostrar(Vista v) {
        String atual = (String) origem.getSelectedItem();
        if (v.portas().size() + 1 != origem.getItemCount()) {
            montandoOrigens = true;
            origem.removeAllItems();
            origem.addItem(ROUND_ROBIN);
            for (int porta : v.portas()) {
                origem.addItem(String.valueOf(porta));
            }
            if (atual != null) {
                origem.setSelectedItem(atual);
            }
            montandoOrigens = false;
        }
        for (JButton botao : botoes) {
            String dono = v.assentos().getOrDefault(botao.getText(), "?");
            botao.setBackground(dono.equals("LIVRE") ? Tema.LIVRE : Tema.OCUPADO);
            botao.setToolTipText(dono.equals("LIVRE") ? "livre" : "vendido para " + dono);
        }
        vista.setText("visto por " + v.servidor());
        vista.setForeground(Tema.TEXTO);
    }

    private void reservarSelecionado() {
        if (assentoSelecionado == null) {
            System.out.println("Clique em um assento na grade antes de reservar.");
            return;
        }
        String assento = assentoSelecionado;
        String nome = cliente.getText().trim();
        Apoio.executar(() -> new CinemaClient(cluster.balanceador()).reservar(SESSAO, assento, nome),
                texto -> {
                    System.out.println(texto);
                    atualizar();
                });
    }

    /** Seis reservas seguidas (A1..A6) pelo round-robin: o log mostra o servidor de cada uma. */
    private void seguidas() {
        String nome = cliente.getText().trim();
        Apoio.executar(() -> {
            CinemaClient cinema = new CinemaClient(cluster.balanceador());
            StringBuilder texto = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                texto.append(cinema.reservar(SESSAO, ConcurrencyTester.assento(i), nome)).append('\n');
            }
            return texto.toString();
        }, texto -> {
            System.out.print(texto);
            atualizar();
        });
    }
}
