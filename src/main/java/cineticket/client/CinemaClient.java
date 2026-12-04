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
        ResultadoReserva resultado = reservarDetalhado(sessao, assento, cliente);
        if (!resultado.codigo().equals(ResultadoReserva.CODIGO_OK)) {
            return resultado.mensagem();
        }
        return "[" + resultado.servidor() + "] " + resultado.mensagem()
                + " (total de reservas: " + resultado.totalReservas() + ")";
    }

    /** Mesma reserva de reservar(), mas devolve os dados em vez de texto (usado pelos testes). */
    public ResultadoReserva reservarDetalhado(String sessao, String assento, String cliente) {
        long inicio = System.currentTimeMillis();
        ServerConnection servidor = balanceador.proximoServidorSaudavel();
        if (servidor == null) {
            return new ResultadoReserva(cliente, assento, "-", false,
                    ResultadoReserva.CODIGO_SEM_SERVIDOR, SEM_SERVIDOR, -1, tempo(inicio));
        }
        try {
            ReservaReply resposta = servidor.cinema()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .reservarAssento(ReservaRequest.newBuilder()
                            .setSessao(sessao).setAssento(assento).setCliente(cliente).build());
            return new ResultadoReserva(cliente, assento, resposta.getServidor(), resposta.getSucesso(),
                    ResultadoReserva.CODIGO_OK, resposta.getMensagem(), resposta.getTotalReservas(),
                    tempo(inicio));
        } catch (StatusRuntimeException e) {
            return new ResultadoReserva(cliente, assento, servidor.nome(), false,
                    e.getStatus().getCode().name(), descreverErro(servidor, e), -1, tempo(inicio));
        }
    }

    private static long tempo(long inicio) {
        return System.currentTimeMillis() - inicio;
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

    /** Texto com os servidores conhecidos, um por linha. */
    public String descreverServidores() {
        String texto = "Servidores conhecidos:";
        for (ServerConnection servidor : balanceador.servidores()) {
            texto += "\n  " + servidor.nome();
        }
        return texto;
    }

    /** "Atualizar lista": fecha os canais antigos e cria novos. */
    public void atualizarLista(NameServiceClient nomes) {
        balanceador.fechar();
        balanceador = criarBalanceador(nomes.buscarServidores());
    }

    public LoadBalancer balanceador() {
        return balanceador;
    }

    public void fechar() {
        balanceador.fechar();
    }

    public static void main(String[] args) {
        String enderecoNomes = args.length > 0 ? args[0] : "localhost:50050";
        NameServiceClient nomes = new NameServiceClient(enderecoNomes);
        CinemaClient cliente = new CinemaClient(criarBalanceador(nomes.buscarServidores()));
        System.out.println(cliente.descreverServidores());
        new ClientMenu(cliente, nomes).executar();
        cliente.fechar();
        nomes.fechar();
    }
}
