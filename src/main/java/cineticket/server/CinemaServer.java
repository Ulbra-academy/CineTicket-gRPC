package cineticket.server;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.protobuf.services.HealthStatusManager;
import java.util.concurrent.TimeUnit;

/**
 * Programa principal do servidor de cinema.
 * Uso: CinemaServer porta [--nomes host:porta] [--redis host:porta]
 */
public class CinemaServer {

    private final int porta;
    private final Server servidor;
    private final NameServiceRegistrar registrar;
    private final SeatRepository repositorio;
    private boolean encerrado = false;

    public CinemaServer(int porta, SeatRepository repositorio, String enderecoNomes) {
        this.porta = porta;
        this.repositorio = repositorio;
        HealthStatusManager saude = new HealthStatusManager();
        saude.setStatus("", ServingStatus.SERVING);
        CinemaServiceImpl servico = new CinemaServiceImpl(repositorio, "localhost:" + porta);
        this.servidor = ServerBuilder.forPort(porta)
                .addService(servico)
                .addService(saude.getHealthService())
                .build();
        this.registrar = new NameServiceRegistrar(enderecoNomes, "localhost", porta);
        new ServerConsole(saude, servico, () -> encerrar()).iniciar();
    }

    public void iniciar() throws Exception {
        servidor.start();
        System.out.println("[" + porta + "] Servidor de cinema no ar");
        registrar.registrar();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> encerrar()));
    }

    // synchronized: "sair" e Ctrl+C podem chamar ao mesmo tempo; só um deve encerrar.
    public synchronized void encerrar() {
        if (encerrado) {
            return;
        }
        encerrado = true;
        registrar.remover();
        registrar.fechar();
        servidor.shutdown();
        try {
            servidor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        repositorio.fechar();
        System.out.println("[" + porta + "] Servidor encerrado");
    }

    public void aguardar() throws InterruptedException {
        servidor.awaitTermination();
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.out.println("Uso: CinemaServer <porta> [--nomes host:porta] [--redis host:porta]");
            return;
        }
        int porta = Integer.parseInt(args[0]);
        String nomes = valorDaOpcao(args, "--nomes", "localhost:50050");
        String redis = valorDaOpcao(args, "--redis", null);

        SeatRepository repositorio;
        if (redis == null) {
            repositorio = new LocalSeatRepository();
        } else {
            String[] partes = redis.split(":");
            repositorio = new RedisSeatRepository(partes[0], Integer.parseInt(partes[1]));
        }
        CinemaServer cinema = new CinemaServer(porta, repositorio, nomes);
        cinema.iniciar();
        cinema.aguardar();
    }

    private static String valorDaOpcao(String[] args, String opcao, String padrao) {
        for (int i = 1; i < args.length - 1; i++) {
            if (args[i].equals(opcao)) {
                return args[i + 1];
            }
        }
        return padrao;
    }
}
