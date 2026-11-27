package cineticket.client;

import cineticket.grpc.AssentosReply;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.ServerInfo;
import cineticket.grpc.SessaoRequest;
import io.grpc.StatusRuntimeException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

/**
 * Cliente de console: escolhe o servidor pelo LoadBalancer e faz as chamadas
 * de reserva. Os métodos reservar/listarAssentos devolvem o texto para a tela.
 */
public class CinemaClient {

    public static final String SEM_SERVIDOR = "Nenhum servidor saudável disponível";
    private static final String SESSAO = "sessao-1";

    private LoadBalancer balanceador;

    public CinemaClient(LoadBalancer balanceador) {
        this.balanceador = balanceador;
    }

    public String reservar(String sessao, String assento, String cliente) {
        ServerConnection servidor = balanceador.proximoServidorSaudavel();
        if (servidor == null) {
            return SEM_SERVIDOR;
        }
        try {
            ReservaReply resposta = servidor.cinema()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .reservarAssento(ReservaRequest.newBuilder()
                            .setSessao(sessao).setAssento(assento).setCliente(cliente).build());
            return "[" + resposta.getServidor() + "] " + resposta.getMensagem()
                    + " (total de reservas: " + resposta.getTotalReservas() + ")";
        } catch (StatusRuntimeException e) {
            return descreverErro(servidor, e);
        }
    }

    public String listarAssentos(String sessao) {
        ServerConnection servidor = balanceador.proximoServidorSaudavel();
        if (servidor == null) {
            return SEM_SERVIDOR;
        }
        try {
            AssentosReply resposta = servidor.cinema()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .listarAssentos(SessaoRequest.newBuilder().setSessao(sessao).build());
            String texto = "[" + resposta.getServidor() + "] assentos de " + sessao + ":";
            Map<String, String> ordenados = new TreeMap<String, String>(resposta.getAssentosMap());
            for (Map.Entry<String, String> assento : ordenados.entrySet()) {
                texto += "\n  " + assento.getKey() + " = " + assento.getValue();
            }
            return texto;
        } catch (StatusRuntimeException e) {
            return descreverErro(servidor, e);
        }
    }

    private String descreverErro(ServerConnection servidor, StatusRuntimeException e) {
        String codigo = e.getStatus().getCode().name();
        if (codigo.equals("DEADLINE_EXCEEDED")) {
            return "Servidor " + servidor.nome() + " demorou mais de "
                    + ServerConnection.PRAZO_SEGUNDOS + " s (DEADLINE_EXCEEDED)";
        }
        if (codigo.equals("UNAVAILABLE")) {
            return "Servidor " + servidor.nome() + " fora do ar (UNAVAILABLE)";
        }
        return "Erro no servidor " + servidor.nome() + ": " + codigo;
    }

    /** Monta o balanceador com um canal por servidor informado pelo Serviço de Nomes. */
    public static LoadBalancer criarBalanceador(List<ServerInfo> infos) {
        List<ServerConnection> conexoes = new ArrayList<ServerConnection>();
        for (ServerInfo info : infos) {
            conexoes.add(new ServerConnection(info.getHost(), info.getPort()));
        }
        return new LoadBalancer(conexoes);
    }

    private void listarServidores() {
        System.out.println("Servidores conhecidos:");
        for (ServerConnection servidor : balanceador.servidores()) {
            System.out.println("  " + servidor.nome());
        }
    }

    /** "Atualizar lista": fecha os canais antigos e cria novos. */
    private void atualizarLista(NameServiceClient nomes) {
        balanceador.fechar();
        balanceador = criarBalanceador(nomes.buscarServidores());
        listarServidores();
    }

    private void enviarSeguidas(Scanner teclado) {
        System.out.print("Quantas reservas? ");
        int quantidade = Integer.parseInt(teclado.nextLine().trim());
        for (int i = 1; i <= quantidade; i++) {
            System.out.println(reservar(SESSAO, ConcurrencyTester.assento(i - 1), "cliente-seq-" + i));
        }
    }

    private void testarConcorrencia(Scanner teclado) {
        System.out.print("Quantas threads? ");
        int threads = Integer.parseInt(teclado.nextLine().trim());
        ConcurrencyTester testador = new ConcurrencyTester(balanceador);
        // Sessão nova a cada teste, para a sala começar vazia.
        String sessao = "teste-" + System.currentTimeMillis();
        testador.testarMesmoAssento(sessao, "A1", threads);
        testador.testarAssentosDiferentes(sessao + "-b", threads);
    }

    private void menu(NameServiceClient nomes) {
        Scanner teclado = new Scanner(System.in);
        String opcao = "";
        while (!opcao.equals("0")) {
            System.out.println("\n1 listar servidores | 2 atualizar lista | 3 reservar assento | "
                    + "4 ver assentos | 5 enviar N reservas | 6 teste de concorrência | 0 sair");
            opcao = teclado.nextLine().trim();
            try {
                executarOpcao(opcao, teclado, nomes);
            } catch (NumberFormatException e) {
                System.out.println("Digite um número válido.");
            }
        }
    }

    private void executarOpcao(String opcao, Scanner teclado, NameServiceClient nomes) {
        if (opcao.equals("1")) {
            listarServidores();
        } else if (opcao.equals("2")) {
            atualizarLista(nomes);
        } else if (opcao.equals("3")) {
            System.out.print("Assento (ex.: A1): ");
            String assento = teclado.nextLine().trim();
            System.out.print("Seu nome de cliente: ");
            String cliente = teclado.nextLine().trim();
            System.out.println(reservar(SESSAO, assento, cliente));
        } else if (opcao.equals("4")) {
            System.out.println(listarAssentos(SESSAO));
        } else if (opcao.equals("5")) {
            enviarSeguidas(teclado);
        } else if (opcao.equals("6")) {
            testarConcorrencia(teclado);
        }
    }

    public static void main(String[] args) {
        String enderecoNomes = args.length > 0 ? args[0] : "localhost:50050";
        NameServiceClient nomes = new NameServiceClient(enderecoNomes);
        CinemaClient cliente = new CinemaClient(criarBalanceador(nomes.buscarServidores()));
        cliente.listarServidores();
        cliente.menu(nomes);
        cliente.balanceador.fechar();
        nomes.fechar();
    }
}