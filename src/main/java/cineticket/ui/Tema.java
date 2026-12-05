package cineticket.ui;

import java.awt.Color;
import javax.swing.JComponent;
import javax.swing.Painter;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

/**
 * Tema escuro da interface: Nimbus (já vem no JDK) com as cores trocadas pelo UIManager.
 * Sem dependência nova. Verde e vermelho seguem com o mesmo sentido: livre/ocupado, OK/erro.
 */
final class Tema {

    static final Color FUNDO = new Color(0x2B2B2B);
    static final Color FUNDO_TEXTO = new Color(0x1E1E1E);
    static final Color TEXTO = new Color(0xE0E0E0);
    static final Color TEXTO_FRACO = new Color(0x9E9E9E);
    /** Assento livre / ocupado (fundo do botão, texto branco). */
    static final Color LIVRE = new Color(0x2E7D32);
    static final Color OCUPADO = new Color(0xC62828);
    /** Texto verde/vermelho sobre o fundo escuro (mais claro, para ter contraste). */
    static final Color OK = new Color(0x66BB6A);
    static final Color ERRO = new Color(0xEF5350);
    static final Color SELECAO = new Color(0xFFD54F);

    private Tema() {
    }

    /** Chamar antes de criar qualquer componente. Se o Nimbus não existir, fica o tema padrão. */
    static void aplicar() {
        UIManager.put("control", FUNDO);
        UIManager.put("info", new Color(0x3C3F41));
        UIManager.put("nimbusBase", new Color(0x3A3F47));
        UIManager.put("nimbusAlertYellow", new Color(0xF8BB00));
        UIManager.put("nimbusDisabledText", new Color(0x808080));
        UIManager.put("nimbusFocus", new Color(0x73A4D1));
        UIManager.put("nimbusGreen", new Color(0x4CAF50));
        UIManager.put("nimbusInfoBlue", new Color(0x428BDD));
        UIManager.put("nimbusLightBackground", FUNDO_TEXTO);
        UIManager.put("nimbusOrange", new Color(0xBF6204));
        UIManager.put("nimbusRed", new Color(0xA92E22));
        UIManager.put("nimbusSelectedText", Color.WHITE);
        UIManager.put("nimbusSelectionBackground", new Color(0x2F65CA));
        UIManager.put("text", TEXTO);
        UIManager.put("Table.alternateRowColor", new Color(0x262626));
        UIManager.put("Table.gridColor", new Color(0x3C3C3C));
        UIManager.put("TitledBorder.titleColor", TEXTO);
        pintarControles();
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                 | UnsupportedLookAndFeelException e) {
            System.out.println("Tema escuro indisponível, usando o padrão: " + e);
        }
    }

    static final Color BOTAO = new Color(0x3D4450);
    static final Color BOTAO_SOBRE = new Color(0x4C566A);
    static final Color BOTAO_PRESSIONADO = new Color(0x2A303A);
    static final Color BOTAO_BORDA = new Color(0x8A94A6);

    private static Painter<JComponent> fundo(Color cor) {
        return (g, c, w, h) -> {
            g.setColor(cor);
            g.fillRoundRect(0, 0, w - 1, h - 1, 8, 8);
            g.setColor(BOTAO_BORDA);
            g.drawRoundRect(0, 0, w - 1, h - 1, 8, 8);
        };
    }

    /**
     * O Nimbus clareia a cor base nos botões (cinza-médio com texto claro, sem contraste).
     * Por isso o fundo dos botões, cabeçalhos de tabela e combos é desenhado aqui, escuro, com texto branco.
     */
    private static void pintarControles() {
        String[] estados = {"Enabled", "Focused", "Default", "Default+Focused"};
        for (String tipo : new String[] {"Button", "ToggleButton"}) {
            for (String e : estados) {
                UIManager.put(tipo + "[" + e + "].backgroundPainter", fundo(BOTAO));
            }
            for (String e : new String[] {"MouseOver", "Focused+MouseOver", "Default+MouseOver", "Default+Focused+MouseOver"}) {
                UIManager.put(tipo + "[" + e + "].backgroundPainter", fundo(BOTAO_SOBRE));
            }
            for (String e : new String[] {"Pressed", "Focused+Pressed", "Default+Pressed", "Default+Focused+Pressed"}) {
                UIManager.put(tipo + "[" + e + "].backgroundPainter", fundo(BOTAO_PRESSIONADO));
            }
            for (String e : new String[] {"Enabled", "Focused", "Default", "Default+Focused", "MouseOver",
                    "Pressed", "Focused+MouseOver", "Focused+Pressed", "Default+MouseOver", "Default+Pressed"}) {
                UIManager.put(tipo + "[" + e + "].textForeground", Color.WHITE);
            }
        }
        UIManager.put("ToggleButton[Selected].backgroundPainter", fundo(BOTAO_SOBRE));
        UIManager.put("ToggleButton[Focused+Selected].backgroundPainter", fundo(BOTAO_SOBRE));
        String cab = "TableHeader:\"TableHeader.renderer\"";
        for (String e : new String[] {"Enabled", "Enabled+Focused", "MouseOver", "Pressed"}) {
            UIManager.put(cab + "[" + e + "].backgroundPainter", fundo(BOTAO));
        }
        UIManager.put("ComboBox[Enabled].backgroundPainter", fundo(BOTAO));
        UIManager.put("ComboBox[Focused].backgroundPainter", fundo(BOTAO));
        UIManager.put("ComboBox[Focused+MouseOver].backgroundPainter", fundo(BOTAO_SOBRE));
        UIManager.put("ComboBox[MouseOver].backgroundPainter", fundo(BOTAO_SOBRE));
        UIManager.put("ComboBox[Pressed].backgroundPainter", fundo(BOTAO_PRESSIONADO));
        UIManager.put("ComboBox[Enabled].textForeground", Color.WHITE);
        UIManager.put("ComboBox:\"ComboBox.arrowButton\"[Enabled].backgroundPainter", fundo(BOTAO));
        UIManager.put("ComboBox:\"ComboBox.arrowButton\"[MouseOver].backgroundPainter", fundo(BOTAO_SOBRE));
        UIManager.put("ComboBox:\"ComboBox.arrowButton\"[Pressed].backgroundPainter", fundo(BOTAO_PRESSIONADO));
        UIManager.put("ComboBox:\"ComboBox.arrowButton\"[Enabled].foreground", Color.WHITE);
    }
}
