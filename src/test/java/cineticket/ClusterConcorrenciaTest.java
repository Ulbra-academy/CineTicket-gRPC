package cineticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cineticket.client.ConcurrencyTester;
import cineticket.client.LoadBalancer;
import cineticket.client.ServerConnection;
import cineticket.client.VerificadorDeVendas;
import cineticket.server.CinemaServiceImpl;
import cineticket.server.LocalSeatRepository;
import cineticket.server.RedisSeatRepository;
import cineticket.server.SeatRepository;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import redis.clients.jedis.JedisPooled;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Cluster inteiro in-process: dois CinemaServiceImpl (50051 e 50052), LoadBalancer
 * round-robin e ConcurrencyTester disputando o MESMO assento A1 com 20 threads.
 * Mostra a diferenca entre estado local (venda dupla) e estado central (uma venda).
 */
class ClusterConcorrenciaTest {

    private static final String SESSAO = "sessao-1";
    private static final String NOME_A = "localhost:50051";
    private static final String NOME_B = "localhost:50052";

    private final List<Server> servidores = new ArrayList<>();
    private final List<ManagedChannel> canais = new ArrayList<>();
    private final List<SeatRepository> repositorios = new ArrayList<>();
    private LoadBalancer balanceador;

    @BeforeEach
    void preparar() {
        servidores.clear();
        canais.clear();
        repositorios.clear();
    }

    @AfterEach
    void limpar() throws Exception {
        if (balanceador != null) {
            balanceador.fechar();
        }
        for (Server servidor : servidores) {
            servidor.shutdownNow();
        }
        for (ManagedChannel canal : canais) {
            canal.shutdownNow();
        }
        for (SeatRepository repositorio : repositorios) {
            repositorio.fechar();
        }
    }

    /** Sobe uma instancia do CinemaServiceImpl in-process com o repositorio dado e devolve a conexao. */
    private ServerConnection subir(String endereco, String nomeInProcess, SeatRepository repositorio)
            throws Exception {
        repositorios.add(repositorio);
        HealthStatusManager saude = new HealthStatusManager();
        servidores.add(InProcessServerBuilder.forName(nomeInProcess)
                .addService(new CinemaServiceImpl(repositorio, endereco))
                .addService(saude.getHealthService())
                .build().start());
        ManagedChannel canal = InProcessChannelBuilder.forName(nomeInProcess).build();
        canais.add(canal);
        return new ServerConnection(endereco, canal);
    }

    /** Monta o cluster com duas instancias (A e B) e devolve o testador que usa o balanceador. */
    private ConcurrencyTester montarCluster(SeatRepository repositorioA, SeatRepository repositorioB,
                                            String sufixo) throws Exception {
        List<ServerConnection> conexoes = new ArrayList<>();
        conexoes.add(subir(NOME_A, "cluster-A-" + sufixo, repositorioA));
        conexoes.add(subir(NOME_B, "cluster-B-" + sufixo, repositorioB));
        balanceador = new LoadBalancer(conexoes);
        return new ConcurrencyTester(balanceador);
    }

    @Test
    void clusterLocalVendeDuasVezes() throws Exception {
        // Cada instancia tem a sua memoria: as duas aceitam A1.
        ConcurrencyTester testador = montarCluster(
                new LocalSeatRepository(), new LocalSeatRepository(), "local");
        testador.testarMesmoAssento(SESSAO, "A1", 20);
        VerificadorDeVendas verificador = new VerificadorDeVendas(testador.resultados());
        assertEquals(2, testador.sucessos());
        assertEquals(2, verificador.vendasDe("A1"));
        assertTrue(verificador.houveVendaDupla());
    }

    @Test
    void clusterComEstadoCentralVendeUmaVez() throws Exception {
        // As duas instancias compartilham o mesmo repositorio (estado central).
        SeatRepository central = new LocalSeatRepository();
        ConcurrencyTester testador = montarCluster(central, central, "central");
        testador.testarMesmoAssento(SESSAO, "A1", 20);
        VerificadorDeVendas verificador = new VerificadorDeVendas(testador.resultados());
        assertEquals(1, testador.sucessos());
        assertEquals(1, verificador.vendasDe("A1"));
        assertFalse(verificador.houveVendaDupla());
    }

    @Test
    void clusterComRedisVendeUmaVez() throws Exception {
        Assumptions.assumeTrue(existeRedis(), "Redis nao encontrado em localhost:6379");
        // Sessao unica: o teste nao mexe em assentos de outras execucoes.
        String sessao = "cluster-" + System.nanoTime();
        ConcurrencyTester testador = montarCluster(
                new RedisSeatRepository("localhost", 6379),
                new RedisSeatRepository("localhost", 6379), "redis");
        try {
            testador.testarMesmoAssento(sessao, "A1", 20);
            VerificadorDeVendas verificador = new VerificadorDeVendas(testador.resultados());
            assertEquals(1, testador.sucessos());
            assertEquals(1, verificador.vendasDe("A1"));
            assertFalse(verificador.houveVendaDupla());
        } finally {
            try (JedisPooled limpeza = new JedisPooled("localhost", 6379)) {
                limpeza.del("assento:" + sessao + ":A1");
            }
        }
    }

    private boolean existeRedis() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 6379), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
