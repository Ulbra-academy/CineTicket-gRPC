package cineticket.ui;

import java.awt.Color;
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
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException
                 | UnsupportedLookAndFeelException e) {
            System.out.println("Tema escuro indisponível, usando o padrão: " + e);
        }
    }
}
