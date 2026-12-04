package cineticket.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Roteiro da interface com processos reais (nomes, 50051, 50052, 50053) e o Redis:
 * clica nos botões de verdade (doClick na EDT) e confere tabela, veredito e log.
 * Pesado (sobe JVMs filhas): só roda com -Dinterface.integracao=true, com tela e Redis.
 *   ./mvnw -B test -Dtest=InterfaceIntegracaoTest -Dinterface.integracao=true
 * Capturas em PNG da janela vão para -Dinterface.capturas=<pasta> (padrão target/capturas-interface).
 */
class InterfaceIntegracaoTest {

    private static final String REDIS = "localhost:6379";
    private static final int[] PORTAS = {50050, 50051, 50052, 50053};

    private JFrame janela;
    private PainelLog log;
    private File capturas;

    @Test
    void roteiroCompletoDaInterface() throws Exception {
        assumeTrue(Boolean.getBoolean("interface.integracao"), "rode com -Dinterface.integracao=true");
        assumeFalse(GraphicsEnvironment.isHeadless(), "precisa de tela (DISPLAY)");
        assumeTrue(GerenciadorCluster.redisNoAr(REDIS), "precisa do Redis em " + REDIS);
        for (int porta : PORTAS) {
            assumeFalse(emUso(porta), "porta " + porta + " já está em uso");
        }
        capturas = new File(System.getProperty("interface.capturas", "target/capturas-interface"));
        capturas.mkdirs();

        PrintStream original = System.out;
        GerenciadorCluster cluster = new GerenciadorCluster(REDIS, true);
        CountDownLatch fechou = new CountDownLatch(1);
        try {
            SwingUtilities.invokeAndWait(() -> {
                Tema.aplicar();
                log = new PainelLog();
                System.setOut(log.saidaDoConsole(original));
                janela = CineTicketApp.criarJanela(cluster, log, fechou::countDown);
                janela.setVisible(true);
                CineTicketApp.iniciarCluster(cluster);
            });
            roteiro();
            original.println(">>> fechando a janela (WINDOW_CLOSING)");
            naEdt(() -> {
                janela.dispatchEvent(new WindowEvent(janela, WindowEvent.WINDOW_CLOSING));
                return null;
            });
            assertTrue(fechou.await(30, TimeUnit.SECONDS), "a janela não terminou de fechar");
            esperar("processos filhos encerrados", () -> ProcessHandle.current().children()
                    .noneMatch(ProcessHandle::isAlive), 15);
            for (int porta : PORTAS) {
                esperar("porta " + porta + " livre", () -> !emUso(porta), 10);
            }
        } finally {
            System.setOut(original);
            cluster.encerrarTudo();
        }
    }

    private void roteiro() throws Exception {
        etapa("cluster sobe em modo Redis");
        esperarSaude(50051, "SERVING", 30);
        esperarSaude(50052, "SERVING", 30);
        esperar("Modo = Redis", () -> "Redis".equals(celula(50051, 3)), 10);
        capturar("1-inicio-redis");

        etapa("tamanho mínimo: todos os botões inteiros e visíveis");
        naEdt(() -> {
            janela.setSize(CineTicketApp.TAMANHO_MINIMO);
            janela.validate();
            return null;
        });
        Thread.sleep(500);
        conferirBotoesVisiveis();
        capturar("2-tamanho-minimo-1200x800");

        etapa("log sem LISTOU depois de vários refresh");
        Thread.sleep(7000);
        assertFalse(texto().contains("LISTOU"), "o log não devia ter linhas LISTOU");

        etapa("Disparar em modo Redis: 1 venda, veredito OK");
        clicar("Disparar");
        esperar("veredito OK", () -> rotulo("veredito").startsWith("<html>OK"), 40);
        assertEquals(20, linhas("chamadas"));
        assertEquals(1, vendidos());
        capturar("3-disparar-redis-ok");

        etapa("6 seguidas: alterna 50051 e 50052");
        clicar("Limpar log");
        clicar("6 seguidas");
        esperar("respostas das duas portas", () -> texto().contains("[localhost:50051]")
                && texto().contains("[localhost:50052]"), 20);

        etapa("visão fixa do servidor 50052");
        naEdt(() -> {
            JComboBox<?> visao = achar(JComboBox.class, "visao");
            visao.setSelectedItem("50052");
            return null;
        });
        esperar("visto por 50052", () -> rotulo("vistoPor").contains("50052"), 10);
        naEdt(() -> {
            achar(JComboBox.class, "visao").setSelectedItem("round-robin");
            return null;
        });

        etapa("reservar selecionado (E8)");
        clicar("Limpar log");
        clicar("E8");
        clicar("Reservar selecionado");
        esperar("resposta da reserva de E8", () -> texto().contains("E8"), 15);

        etapa("off / on na 50051");
        selecionar(50051);
        clicar("Limpar log");
        clicar("off");
        esperarSaude(50051, "NOT_SERVING", 10);
        clicar("6 seguidas");
        esperar("50051 pulado por NOT_SERVING", () -> texto().contains("localhost:50051 pulado: NOT_SERVING"), 20);
        capturar("4-off-50051");
        clicar("on");
        esperarSaude(50051, "SERVING", 10);

        etapa("lento / normal na 50052");
        selecionar(50052);
        clicar("Limpar log");
        clicar("lento");
        esperar("comando lento enviado", () -> texto().contains("comando 'lento' enviado"), 10);
        clicar("6 seguidas");
        esperar("DEADLINE_EXCEEDED no cliente", () -> texto().contains("DEADLINE_EXCEEDED"), 30);
        esperar("servidor desistiu da gravação", () -> texto().contains("DESISTIU"), 15);
        clicar("normal");
        esperar("comando normal enviado", () -> texto().contains("comando 'normal' enviado"), 10);

        etapa("trocar para modo Local");
        naEdt(() -> {
            achar(JComboBox.class, "modo").setSelectedIndex(0);
            return null;
        });
        clicar("Aplicar modo");
        esperar("Modo = Local", () -> "Local".equals(celula(50051, 3)) && "Local".equals(celula(50052, 3)), 20);
        esperarSaude(50051, "SERVING", 30);
        esperarSaude(50052, "SERVING", 30);

        etapa("Disparar em modo Local: 2 vendas, VENDA DUPLA");
        clicar("Disparar");
        esperar("veredito VENDA DUPLA", () -> rotulo("veredito").contains("VENDA DUPLA"), 40);
        assertEquals(2, vendidos());
        assertEquals(2, servidoresQueVenderam().size());
        capturar("5-disparar-local-venda-dupla");

        etapa("sair na 50052 e adicionar de novo");
        selecionar(50052);
        clicar("sair");
        esperar("50052 parado", () -> "parado".equals(celula(50052, 1)), 15);
        definirNovaPorta(50052);
        clicar("Adicionar");
        esperarSaude(50052, "SERVING", 30);

        etapa("adicionar 50053, atualizar lista, derrubar 50053");
        definirNovaPorta(50053);
        clicar("Adicionar");
        esperarSaude(50053, "SERVING", 30);
        clicar("Atualizar lista");
        assertEquals(3, linhas("servidores"));
        capturar("6-tres-servidores");
        selecionar(50053);
        clicar("Limpar log");
        clicar("Derrubar");
        esperar("50053 parado", () -> "parado".equals(celula(50053, 1)), 15);
        clicar("6 seguidas");
        esperar("50053 pulado por UNAVAILABLE", () -> texto().contains("localhost:50053 pulado: UNAVAILABLE"), 20);
        capturar("7-derrubado-50053");
    }

    // ---- apoio -------------------------------------------------------------------------

    private void etapa(String nome) {
        System.err.println(">>> " + nome);
    }

    private void conferirBotoesVisiveis() throws Exception {
        String cortados = naEdt(() -> {
            StringBuilder texto = new StringBuilder();
            verificar(janela.getContentPane(), texto);
            return texto.toString();
        });
        if (!cortados.isEmpty()) {
            fail("botões cortados no tamanho mínimo:" + cortados);
        }
    }

    /** Um botão está cortado se passa da borda do painel que o contém. */
    private void verificar(Container pai, StringBuilder cortados) {
        for (Component filho : pai.getComponents()) {
            if (filho instanceof AbstractButton botao && botao.getText() != null && !botao.getText().isEmpty()) {
                boolean cabe = botao.isShowing() && botao.getWidth() > 0
                        && botao.getX() + botao.getWidth() <= pai.getWidth()
                        && botao.getY() + botao.getHeight() <= pai.getHeight();
                if (!cabe) {
                    cortados.append(' ').append(botao.getText());
                }
            }
            if (filho instanceof Container c) {
                verificar(c, cortados);
            }
        }
    }

    private void capturar(String nome) throws Exception {
        BufferedImage imagem = naEdt(() -> {
            Container conteudo = janela.getContentPane();
            BufferedImage img = new BufferedImage(conteudo.getWidth(), conteudo.getHeight(),
                    BufferedImage.TYPE_INT_RGB);
            conteudo.printAll(img.getGraphics());
            return img;
        });
        File arquivo = new File(capturas, nome + ".png");
        ImageIO.write(imagem, "png", arquivo);
        System.err.println("    captura: " + arquivo.getAbsolutePath());
    }

    private void clicar(String nome) throws Exception {
        naEdt(() -> {
            achar(AbstractButton.class, nome).doClick();
            return null;
        });
    }

    private void selecionar(int porta) throws Exception {
        esperar("linha da porta " + porta, () -> linhaDa(porta) >= 0, 10);
        naEdt(() -> {
            JTable tabela = achar(JTable.class, "servidores");
            int linha = linhaDa(porta);
            tabela.setRowSelectionInterval(linha, linha);
            return null;
        });
    }

    private void definirNovaPorta(int porta) throws Exception {
        naEdt(() -> {
            achar(JSpinner.class, "novaPorta").setValue(porta);
            return null;
        });
    }

    private void esperarSaude(int porta, String saude, int segundos) {
        esperar(porta + " " + saude, () -> saude.equals(celula(porta, 2)), segundos);
    }

    private void esperar(String oQue, Supplier<Boolean> condicao, int segundos) {
        long limite = System.currentTimeMillis() + segundos * 1000L;
        while (System.currentTimeMillis() < limite) {
            if (Boolean.TRUE.equals(naEdtSemErro(condicao))) {
                System.err.println("    ok: " + oQue);
                return;
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        fail("tempo esgotado esperando: " + oQue + "\n--- log ---\n" + naEdtSemErro(this::texto));
    }

    private String texto() {
        return log.texto();
    }

    private String rotulo(String nome) {
        return achar(JLabel.class, nome).getText();
    }

    private int linhas(String tabela) {
        return achar(JTable.class, tabela).getRowCount();
    }

    private int linhaDa(int porta) {
        JTable tabela = achar(JTable.class, "servidores");
        for (int i = 0; i < tabela.getRowCount(); i++) {
            if (Integer.valueOf(porta).equals(tabela.getValueAt(i, 0))) {
                return i;
            }
        }
        return -1;
    }

    private Object celula(int porta, int coluna) {
        int linha = linhaDa(porta);
        return linha < 0 ? null : achar(JTable.class, "servidores").getValueAt(linha, coluna);
    }

    private int vendidos() throws Exception {
        return naEdt(() -> {
            JTable tabela = achar(JTable.class, "chamadas");
            int total = 0;
            for (int i = 0; i < tabela.getRowCount(); i++) {
                if (String.valueOf(tabela.getValueAt(i, 3)).startsWith("vendido")) {
                    total++;
                }
            }
            return total;
        });
    }

    private Set<Object> servidoresQueVenderam() throws Exception {
        return naEdt(() -> {
            JTable tabela = achar(JTable.class, "chamadas");
            Set<Object> servidores = new HashSet<>();
            for (int i = 0; i < tabela.getRowCount(); i++) {
                if (String.valueOf(tabela.getValueAt(i, 3)).startsWith("vendido")) {
                    servidores.add(tabela.getValueAt(i, 2));
                }
            }
            return servidores;
        });
    }

    private <T extends Component> T achar(Class<T> tipo, String nome) {
        T achado = procurar(janela.getContentPane(), tipo, nome);
        if (achado == null) {
            throw new IllegalStateException("componente não encontrado: " + nome);
        }
        return achado;
    }

    private static <T extends Component> T procurar(Container pai, Class<T> tipo, String nome) {
        for (Component filho : pai.getComponents()) {
            if (tipo.isInstance(filho) && nome.equals(filho.getName())) {
                return tipo.cast(filho);
            }
            if (filho instanceof Container c) {
                T achado = procurar(c, tipo, nome);
                if (achado != null) {
                    return achado;
                }
            }
        }
        return null;
    }

    private static <T> T naEdt(Supplier<T> acao) throws Exception {
        AtomicReference<T> resultado = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> resultado.set(acao.get()));
        return resultado.get();
    }

    private static <T> T naEdtSemErro(Supplier<T> acao) {
        try {
            return naEdt(acao);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean emUso(int porta) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", porta), 300);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
