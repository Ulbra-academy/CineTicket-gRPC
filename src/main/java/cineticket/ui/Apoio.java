package cineticket.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.ActionListener;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;

/** Apoio da interface: trabalho bloqueante fora da EDT, botões e linhas de controles. */
final class Apoio {

    /** Trabalho bloqueante (gRPC, processos, sockets). */
    interface Trabalho<T> {
        T executar() throws Exception;
    }

    private Apoio() {
    }

    /** Roda o trabalho em SwingWorker e entrega o resultado na EDT. Erros vão para o log. */
    static <T> void executar(Trabalho<T> trabalho, Consumer<T> aoTerminar) {
        executar(trabalho, aoTerminar, causa -> System.out.println("Erro: " + causa));
    }

    /** Igual ao anterior, mas o erro vai para quem chamou (na EDT). */
    static <T> void executar(Trabalho<T> trabalho, Consumer<T> aoTerminar, Consumer<Throwable> aoFalhar) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return trabalho.executar();
            }

            @Override
            protected void done() {
                try {
                    aoTerminar.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    aoFalhar.accept(e.getCause() == null ? e : e.getCause());
                }
            }
        }.execute();
    }

    /** Botão com nome igual ao texto (o teste da interface procura o botão pelo nome). */
    static JButton botaoSimples(String texto, ActionListener acao) {
        JButton botao = new JButton(texto);
        botao.setName(texto);
        botao.addActionListener(acao);
        return botao;
    }

    /** Botão comum da interface: fundo escuro, texto branco, com hover. (Os assentos usam botaoSimples: têm cor própria.) */
    static JButton botao(String texto, ActionListener acao) {
        JButton botao = botaoSimples(texto, acao);
        // BasicButtonUI: o Nimbus clareia o fundo dos botões (cinza com texto branco, sem contraste).
        // Aqui o fundo é escuro e sólido, com texto branco, e muda no hover e ao pressionar.
        botao.setUI(new BasicButtonUI());
        botao.setOpaque(true);
        botao.setFocusPainted(false);
        botao.setForeground(Color.WHITE);
        botao.setBackground(Tema.BOTAO);
        botao.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Tema.BOTAO_BORDA, 1, true),
                BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        botao.addChangeListener(e -> {
            ButtonModel m = botao.getModel();
            botao.setBackground(m.isPressed() ? Tema.BOTAO_PRESSIONADO : m.isRollover() ? Tema.BOTAO_SOBRE : Tema.BOTAO);
        });
        return botao;
    }

    /** Cabeçalho da tabela escuro com texto branco (o Nimbus o deixa cinza com texto claro). */
    static void cabecalhoEscuro(javax.swing.JTable tabela) {
        javax.swing.table.DefaultTableCellRenderer r = new javax.swing.table.DefaultTableCellRenderer();
        r.setOpaque(true);
        r.setBackground(Tema.BOTAO);
        r.setForeground(Color.WHITE);
        r.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 1, Tema.BOTAO_BORDA));
        tabela.getTableHeader().setDefaultRenderer(r);
    }

    /** Uma linha de controles alinhados à esquerda. */
    static JPanel linha(Component... itens) {
        JPanel linha = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 3));
        for (Component item : itens) {
            linha.add(item);
        }
        return linha;
    }

    /**
     * Linhas empilhadas, uma embaixo da outra. Cada barra de controles é dividida em linhas
     * curtas: um FlowLayout numa linha só corta os últimos botões quando o painel é estreito.
     */
    static JPanel pilha(Component... linhas) {
        JPanel pilha = new JPanel(new GridLayout(0, 1, 0, 0));
        for (Component linha : linhas) {
            pilha.add(linha);
        }
        return pilha;
    }

    /** Borda com título e margem interna, igual em todos os painéis. */
    static Border moldura(String titulo) {
        return BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(titulo),
                BorderFactory.createEmptyBorder(4, 6, 6, 6));
    }
}
