package cineticket.client;

import java.util.Scanner;

/** Menu de console do cliente: lê as opções do teclado e chama o CinemaClient. */
public class ClientMenu {

    private static final String SESSAO = "sessao-1";

    private final CinemaClient cliente;
    private final NameServiceClient nomes;

    public ClientMenu(CinemaClient cliente, NameServiceClient nomes) {
        this.cliente = cliente;
        this.nomes = nomes;
    }

    public void executar() {
        Scanner teclado = new Scanner(System.in);
        String opcao = "";
        while (!opcao.equals("0") && teclado.hasNextLine()) {
            System.out.println("\n1 listar servidores | 2 atualizar lista | 3 reservar assento | "
                    + "4 ver assentos | 5 enviar N reservas | 6 teste de concorrência | 0 sair");
            opcao = teclado.nextLine().trim();
            try {
                executarOpcao(opcao, teclado);
            } catch (NumberFormatException e) {
                System.out.println("Digite um número válido.");
            }
        }
    }

    private void executarOpcao(String opcao, Scanner teclado) {
        if (opcao.equals("1")) {
            System.out.println(cliente.descreverServidores());
        } else if (opcao.equals("2")) {
            cliente.atualizarLista(nomes);
            System.out.println(cliente.descreverServidores());
        } else if (opcao.equals("3")) {
            reservarUm(teclado);
        } else if (opcao.equals("4")) {
            System.out.println(cliente.listarAssentos(SESSAO));
        } else if (opcao.equals("5")) {
            enviarSeguidas(teclado);
        } else if (opcao.equals("6")) {
            testarConcorrencia(teclado);
        }
    }

    private void reservarUm(Scanner teclado) {
        System.out.print("Assento (ex.: A1): ");
        String assento = teclado.nextLine().trim();
        System.out.print("Seu nome de cliente: ");
        String nome = teclado.nextLine().trim();
        System.out.println(cliente.reservar(SESSAO, assento, nome));
    }

    private void enviarSeguidas(Scanner teclado) {
        System.out.print("Quantas reservas? ");
        int quantidade = Integer.parseInt(teclado.nextLine().trim());
        for (int i = 1; i <= quantidade; i++) {
            System.out.println(cliente.reservar(SESSAO, ConcurrencyTester.assento(i - 1), "cliente-seq-" + i));
        }
    }

    private void testarConcorrencia(Scanner teclado) {
        System.out.print("Quantas threads? ");
        int threads = Integer.parseInt(teclado.nextLine().trim());
        ConcurrencyTester testador = new ConcurrencyTester(cliente.balanceador());
        // Sessão nova a cada teste, para a sala começar vazia.
        String sessao = "teste-" + System.currentTimeMillis();
        testador.testarMesmoAssento(sessao, "A1", threads);
        System.out.println(new VerificadorDeVendas(testador.resultados()).veredito());
        testador.testarAssentosDiferentes(sessao + "-b", threads);
        System.out.println(new VerificadorDeVendas(testador.resultados()).veredito());
    }
}
