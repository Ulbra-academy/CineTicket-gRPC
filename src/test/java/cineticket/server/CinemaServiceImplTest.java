package cineticket.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cineticket.grpc.AssentosReply;
import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.SessaoRequest;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CinemaServiceImplTest {

    private CinemaServiceImpl servico;
    private Server servidor;
    private ManagedChannel canal;
    private CinemaServiceGrpc.CinemaServiceBlockingStub stub;

    @BeforeEach
    void subirServidor() throws Exception {
        servico = new CinemaServiceImpl(new LocalSeatRepository(), "localhost:50051");
        String nome = InProcessServerBuilder.generateName();
        servidor = InProcessServerBuilder.forName(nome).directExecutor().addService(servico).build().start();
        canal = InProcessChannelBuilder.forName(nome).directExecutor().build();
        stub = CinemaServiceGrpc.newBlockingStub(canal);
    }

    @AfterEach
    void fecharTudo() throws Exception {
        canal.shutdownNow();
        servidor.shutdownNow();
        canal.awaitTermination(5, TimeUnit.SECONDS);
        servidor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private ReservaRequest pedido(String assento, String cliente) {
        return ReservaRequest.newBuilder().setSessao("sessao-1").setAssento(assento).setCliente(cliente).build();
    }

    @Test
    void reservaAssentoLivreEInformaAInstancia() {
        ReservaReply resposta = stub.reservarAssento(pedido("A1", "cliente-3"));

        assertTrue(resposta.getSucesso());
        assertEquals("localhost:50051", resposta.getServidor());
        assertEquals(1, resposta.getTotalReservas());
    }

    @Test
    void segundaReservaDoMesmoAssentoFalha() {
        stub.reservarAssento(pedido("A1", "cliente-1"));

        ReservaReply resposta = stub.reservarAssento(pedido("A1", "cliente-2"));

        assertFalse(resposta.getSucesso());
        assertEquals(1, resposta.getTotalReservas());
    }

    @Test
    void assentoInexistenteEhRecusado() {
        ReservaReply resposta = stub.reservarAssento(pedido("Z9", "cliente-1"));

        assertFalse(resposta.getSucesso());
        assertEquals(0, resposta.getTotalReservas());
    }

    @Test
    void listaTodosOsAssentosComLivreOuCliente() {
        stub.reservarAssento(pedido("A1", "cliente-1"));

        AssentosReply resposta = stub.listarAssentos(SessaoRequest.newBuilder().setSessao("sessao-1").build());

        assertEquals(40, resposta.getAssentosCount());
        assertEquals("cliente-1", resposta.getAssentosOrThrow("A1"));
        assertEquals("LIVRE", resposta.getAssentosOrThrow("A2"));
        assertEquals("localhost:50051", resposta.getServidor());
    }

    @Test
    void modoLentoEstouraODeadlineDoCliente() {
        servico.setLento(true);
        CinemaServiceGrpc.CinemaServiceBlockingStub comPrazoCurto =
                stub.withDeadlineAfter(500, TimeUnit.MILLISECONDS);

        StatusRuntimeException erro = assertThrows(StatusRuntimeException.class,
                () -> comPrazoCurto.reservarAssento(pedido("A1", "cliente-1")));

        assertEquals(Status.Code.DEADLINE_EXCEEDED, erro.getStatus().getCode());
    }

    @Test
    void depoisDeNormalVoltaAResponderRapido() {
        servico.setLento(true);
        servico.setLento(false);

        ReservaReply resposta = stub.withDeadlineAfter(2, TimeUnit.SECONDS).reservarAssento(pedido("A1", "cliente-1"));

        assertTrue(resposta.getSucesso());
    }
}
