package cineticket.ui;

import java.awt.BorderLayout;
import java.awt.Font;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;

/**
 * Log da interface: mostra o que o console mostraria (cliente, servidores filhos, erros).
 * As leituras periódicas (LISTOU) e os "pulado" repetidos ficam ocultos (ver FiltroLog).
 */
public class PainelLog extends JPanel {

    private static final int MAXIMO_LINHAS = 3000;

    private final JTextArea area = new JTextArea();
    private final FiltroLog filtro = new FiltroLog();
    private final JCheckBox tudo = new JCheckBox("mostrar leituras e repetições");
    private final JLabel ocultas = new JLabel(" ");

    public PainelLog() {
        super(new BorderLayout(4, 4));
        setBorder(Apoio.moldura("Log"));
        area.setName("log");
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBackground(Tema.FUNDO_TEXTO);
        area.setForeground(Tema.TEXTO);
        ((DefaultCaret) area.getCaret()).setUpdatePolicy(DefaultCaret.ALWAYS_UPDATE);
        ocultas.setForeground(Tema.TEXTO_FRACO);
        tudo.addActionListener(e -> filtro.mostrarTudo(tudo.isSelected()));

        add(Apoio.linha(Apoio.botao("Limpar log", e -> area.setText("")), tudo, ocultas), BorderLayout.NORTH);
        add(new JScrollPane(area), BorderLayout.CENTER);
    }

    /** Acrescenta uma linha. Pode ser chamado de qualquer thread. */
    public void anexar(String linha) {
        SwingUtilities.invokeLater(() -> escrever(linha));
    }

    /** Texto visível do log (usado pelo teste da interface). */
    String texto() {
        return area.getText();
    }

    private void escrever(String linha) {
        if (!filtro.deveMostrar(linha, System.currentTimeMillis())) {
            ocultas.setText(filtro.ocultas() + " leituras/repetições ocultas");
            return;
        }
        area.append(linha + "\n");
        cortarInicio();
        area.setCaretPosition(area.getDocument().getLength());
    }

    /** Mantém só as últimas linhas, para o log não crescer sem limite numa apresentação longa. */
    private void cortarInicio() {
        int excesso = area.getLineCount() - MAXIMO_LINHAS;
        if (excesso <= 0) {
            return;
        }
        try {
            area.replaceRange("", 0, area.getLineEndOffset(excesso - 1));
        } catch (BadLocationException e) {
            area.setText("");
        }
    }

    /**
     * Saída do console (System.out) que vai também para o log. Cada linha completa
     * vira uma linha do painel; a saída original continua indo para o terminal.
     */
    public PrintStream saidaDoConsole(PrintStream original) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        OutputStream saida = new OutputStream() {
            @Override
            public synchronized void write(int b) {
                original.write(b);
                if (b == '\n') {
                    String linha = buffer.toString(StandardCharsets.UTF_8).stripTrailing();
                    buffer.reset();
                    anexar(linha);
                } else if (b != '\r') {
                    buffer.write(b);
                }
            }
        };
        return new PrintStream(saida, true, StandardCharsets.UTF_8);
    }
}
