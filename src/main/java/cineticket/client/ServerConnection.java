package cineticket.client;

import cineticket.grpc.CinemaServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.health.v1.HealthGrpc;

/**
 * Conexão com UM servidor de cinema: o canal e os stubs são criados uma única vez
 * e reutilizados em todas as chamadas.
 */
public class ServerConnection {

    /** Prazo (deadline) de 2 segundos para health check e chamadas de negócio. */
    public static final long PRAZO_SEGUNDOS = 2;

    private final String nome;
    private final ManagedChannel canal;
    private final CinemaServiceGrpc.CinemaServiceBlockingStub cinema;
    private final HealthGrpc.HealthBlockingStub saude;

    /** Conexão real: nome no formato "host:porta". */
    public ServerConnection(String host, int porta) {
        this(host + ":" + porta,
                ManagedChannelBuilder.forAddress(host, porta).usePlaintext().build());
    }

    /** Usado nos testes, com um canal in-process pronto. */
    public ServerConnection(String nome, ManagedChannel canal) {
        this.nome = nome;
        this.canal = canal;
        this.cinema = CinemaServiceGrpc.newBlockingStub(canal);
        this.saude = HealthGrpc.newBlockingStub(canal);
    }

    public String nome() {
        return nome;
    }

    public CinemaServiceGrpc.CinemaServiceBlockingStub cinema() {
        return cinema;
    }

    public HealthGrpc.HealthBlockingStub saude() {
        return saude;
    }

    public void fechar() {
        canal.shutdownNow();
    }
}