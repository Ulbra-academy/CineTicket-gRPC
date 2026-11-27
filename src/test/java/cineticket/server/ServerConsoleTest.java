package cineticket.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.grpc.health.v1.HealthCheckRequest;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.health.v1.HealthGrpc;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ServerConsoleTest {

    private HealthStatusManager saude;
    private CinemaServiceImpl servico;
    private AtomicBoolean pediuParaSair;
    private ServerConsole console;
    private Server servidor;
    private ManagedChannel canal;

    @BeforeEach
    void montar() throws Exception {
        saude = new HealthStatusManager();
        saude.setStatus("", ServingStatus.SERVING);
        servico = new CinemaServiceImpl(new LocalSeatRepository(), "localhost:50051");
        pediuParaSair = new AtomicBoolean(false);
        console = new ServerConsole(saude, servico, () -> pediuParaSair.set(true));

        String nome = InProcessServerBuilder.generateName();
        servidor = InProcessServerBuilder.forName(nome).directExecutor().addService(saude.getHealthService()).build().start();
        canal = InProcessChannelBuilder.forName(nome).directExecutor().build();
    }

    @AfterEach
    void fecharTudo() throws Exception {
        canal.shutdownNow();
        servidor.shutdownNow();
        canal.awaitTermination(5, TimeUnit.SECONDS);
        servidor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private ServingStatus statusPeloHealthCheck() {
        HealthGrpc.HealthBlockingStub stub = HealthGrpc.newBlockingStub(canal);
        return stub.check(HealthCheckRequest.newBuilder().setService("").build()).getStatus();
    }

    @Test
    void offMudaParaNotServing() {
        console.executar("off");

        assertEquals(ServingStatus.NOT_SERVING, statusPeloHealthCheck());
    }

    @Test
    void onVoltaParaServing() {
        console.executar("off");
        console.executar("on");

        assertEquals(ServingStatus.SERVING, statusPeloHealthCheck());
    }

    @Test
    void lentoLigaOModoLento() {
        console.executar("lento");

        assertTrue(servico.isLento());
    }

    @Test
    void normalDesligaOModoLento() {
        console.executar("lento");
        console.executar("normal");

        assertFalse(servico.isLento());
    }

    @Test
    void statusMostraSaudeEModoLento() {
        console.executar("off");
        console.executar("lento");

        String mensagem = console.executar("status");

        assertTrue(mensagem.contains("NOT_SERVING"));
        assertTrue(mensagem.contains("true"));
    }

    @Test
    void sairAvisaQuemEncerraOServidor() {
        console.executar("sair");

        assertTrue(pediuParaSair.get());
    }

    @Test
    void comandoDesconhecidoNaoMudaNada() {
        String mensagem = console.executar("abracadabra");

        assertTrue(mensagem.contains("desconhecido"));
        assertFalse(pediuParaSair.get());
        assertEquals(ServingStatus.SERVING, statusPeloHealthCheck());
    }
}
