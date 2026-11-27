package cineticket.nameservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cineticket.grpc.Empty;
import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.ServerInfo;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NameServiceImplTest {

    private Server servidor;
    private ManagedChannel canal;
    private NameServiceGrpc.NameServiceBlockingStub stub;

    @BeforeEach
    void subirServidorEmMemoria() throws Exception {
        String nome = InProcessServerBuilder.generateName();
        servidor = InProcessServerBuilder.forName(nome)
                .directExecutor()
                .addService(new NameServiceImpl(new ServerRegistry()))
                .build()
                .start();
        canal = InProcessChannelBuilder.forName(nome).directExecutor().build();
        stub = NameServiceGrpc.newBlockingStub(canal);
    }

    @AfterEach
    void fechar() {
        canal.shutdownNow();
        servidor.shutdownNow();
    }

    private ServerInfo instancia(int porta) {
        return ServerInfo.newBuilder().setHost("localhost").setPort(porta).build();
    }

    @Test
    void listaComecaVazia() {
        assertEquals(0, stub.getServers(Empty.getDefaultInstance()).getServersCount());
    }

    @Test
    void registrarEntaoListarMostraAInstancia() {
        assertTrue(stub.registerServer(instancia(50051)).getOk());

        assertEquals(1, stub.getServers(Empty.getDefaultInstance()).getServersCount());
        assertEquals(50051, stub.getServers(Empty.getDefaultInstance()).getServers(0).getPort());
    }

    @Test
    void registrarDuasVezesMantemUmaSoInstancia() {
        stub.registerServer(instancia(50051));
        stub.registerServer(instancia(50051));

        assertEquals(1, stub.getServers(Empty.getDefaultInstance()).getServersCount());
    }

    @Test
    void removerTiraAInstanciaDaLista() {
        stub.registerServer(instancia(50051));
        stub.registerServer(instancia(50052));

        assertTrue(stub.unregisterServer(instancia(50051)).getOk());

        assertEquals(1, stub.getServers(Empty.getDefaultInstance()).getServersCount());
        assertEquals(50052, stub.getServers(Empty.getDefaultInstance()).getServers(0).getPort());
    }

    @Test
    void removerInstanciaDesconhecidaResponderOkFalso() {
        assertFalse(stub.unregisterServer(instancia(50099)).getOk());
    }
}
