package cineticket.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.Empty;
import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.ServerInfo;
import cineticket.grpc.ServerList;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.protobuf.services.HealthStatusManager;
import io.grpc.stub.StreamObserver;

/**
 * Testa o AutoBalancedClient com um Serviço de Nomes falso e dois cinemas falsos,
 * todos em portas locais livres (porta 0 = o sistema escolhe uma).
 */
class AutoBalancedClientTest {

    private Server nomes;
    private Server cinemaA;
    private Server cinemaB;
    private HealthStatusManager saudeA;
    private HealthStatusManager saudeB;
    private ManagedChannel canal;
    private CinemaServiceGrpc.CinemaServiceBlockingStub stub;

    @BeforeEach
    void subirTudo() throws Exception {
        saudeA = new HealthStatusManager();
        saudeB = new HealthStatusManager();
        cinemaA = subirCinema("A", saudeA);
        cinemaB = subirCinema("B", saudeB);

        nomes = ServerBuilder.forPort(0).addService(new NomesFalso(cinemaA.getPort(), cinemaB.getPort())).build().start();

        canal = AutoBalancedClient.criarCanal("localhost:" + nomes.getPort());
        stub = CinemaServiceGrpc.newBlockingStub(canal).withWaitForReady();
    }

    @AfterEach
    void fecharTudo() throws Exception {
        canal.shutdownNow();
        cinemaA.shutdownNow();
        cinemaB.shutdownNow();
        nomes.shutdownNow();
    }

    @Test
    void respostasAlternamEntreOsDoisServidores() {
        esperarOsDoisResponderem();

        Map<String, Integer> contagem = enviarReservas(10);

        assertEquals(5, contagem.get("A").intValue());
        assertEquals(5, contagem.get("B").intValue());
    }

    @Test
    void servidorForaDoArNaoRecebeChamadas() throws Exception {
        esperarOsDoisResponderem();

        saudeA.setStatus("", ServingStatus.NOT_SERVING);
        esperarAteSoOServidorResponder("B");

        Map<String, Integer> contagem = enviarReservas(10);
        assertEquals(10, contagem.get("B").intValue());
        assertTrue(contagem.get("A") == null);
    }

    // ---------- apoio ----------

    private Server subirCinema(String nome, HealthStatusManager saude) throws Exception {
        return ServerBuilder.forPort(0)
                .addService(new CinemaFalso(nome))
                .addService(saude.getHealthService())
                .build().start();
    }

    // Enquanto os canais ainda conectam, só um servidor pode estar pronto; por isso espera.
    private void esperarOsDoisResponderem() {
        long limite = System.currentTimeMillis() + 10000;
        Map<String, Integer> vistos = new HashMap<>();
        while (vistos.size() < 2 && System.currentTimeMillis() < limite) {
            vistos.put(reservar().getServidor(), 1);
        }
        assertEquals(2, vistos.size());
    }

    // O NOT_SERVING chega ao cliente de forma assíncrona; espera até 10 s.
    private void esperarAteSoOServidorResponder(String esperado) throws Exception {
        long limite = System.currentTimeMillis() + 10000;
        int seguidas = 0;
        while (seguidas < 6 && System.currentTimeMillis() < limite) {
            if (reservar().getServidor().equals(esperado)) {
                seguidas++;
            } else {
                seguidas = 0;
                Thread.sleep(100);
            }
        }
        assertTrue(seguidas >= 6, "o servidor NOT_SERVING continuou recebendo chamadas");
    }

    private Map<String, Integer> enviarReservas(int quantidade) {
        Map<String, Integer> contagem = new HashMap<>();
        for (int i = 0; i < quantidade; i++) {
            String servidor = reservar().getServidor();
            Integer atual = contagem.get(servidor);
            contagem.put(servidor, atual == null ? 1 : atual + 1);
        }
        return contagem;
    }

    private ReservaReply reservar() {
        ReservaRequest pedido = ReservaRequest.newBuilder()
                .setSessao("sessao-1").setAssento("A1").setCliente("cliente-1").build();
        return stub.withDeadlineAfter(5, TimeUnit.SECONDS).reservarAssento(pedido);
    }

    /** Serviço de Nomes falso: sempre devolve os dois cinemas. */
    private static class NomesFalso extends NameServiceGrpc.NameServiceImplBase {
        private final int portaA;
        private final int portaB;

        NomesFalso(int portaA, int portaB) {
            this.portaA = portaA;
            this.portaB = portaB;
        }

        @Override
        public void getServers(Empty pedido, StreamObserver<ServerList> resposta) {
            ServerList lista = ServerList.newBuilder()
                    .addServers(ServerInfo.newBuilder().setHost("localhost").setPort(portaA))
                    .addServers(ServerInfo.newBuilder().setHost("localhost").setPort(portaB))
                    .build();
            resposta.onNext(lista);
            resposta.onCompleted();
        }
    }

    /** Cinema falso: só diz quem respondeu. */
    private static class CinemaFalso extends CinemaServiceGrpc.CinemaServiceImplBase {
        private final String nome;

        CinemaFalso(String nome) {
            this.nome = nome;
        }

        @Override
        public void reservarAssento(ReservaRequest pedido, StreamObserver<ReservaReply> resposta) {
            resposta.onNext(ReservaReply.newBuilder().setSucesso(true).setServidor(nome).build());
            resposta.onCompleted();
        }
    }
}
