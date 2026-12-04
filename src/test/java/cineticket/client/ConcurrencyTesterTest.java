package cineticket.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class ConcurrencyTesterTest {

    private ServidorFalso servidorA;
    private ServidorFalso servidorB;
    private LoadBalancer balanceador;
    private ConcurrencyTester testador;

    @BeforeEach
    void preparar() throws Exception {
        servidorA = new ServidorFalso("ct-A");
        servidorB = new ServidorFalso("ct-B");
        List<ServerConnection> conexoes = new ArrayList<ServerConnection>();
        conexoes.add(servidorA.conexao());
        conexoes.add(servidorB.conexao());
        balanceador = new LoadBalancer(conexoes);
        testador = new ConcurrencyTester(balanceador);
    }

    @AfterEach
    void limpar() {
        balanceador.fechar();
        servidorA.fechar();
        servidorB.fechar();
    }

    @Test
    void mesmoAssentoSoUmaThreadConsegue() {
        // As duas instancias falsas nao compartilham estado; por isso so uma instancia atende
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        testador.testarMesmoAssento("sessao-1", "A1", 20);
        assertEquals(1, testador.sucessos());
        assertEquals(19, testador.falhas());
    }

    @Test
    void assentosDiferentesTodasConseguem() {
        testador.testarAssentosDiferentes("sessao-1", 10);
        assertEquals(10, testador.sucessos());
        assertEquals(0, testador.falhas());
    }

    @Test
    void semServidorSaudavelTodasFalham() {
        servidorA.saude.setStatus("", ServingStatus.NOT_SERVING);
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        testador.testarAssentosDiferentes("sessao-1", 5);
        assertEquals(0, testador.sucessos());
        assertEquals(5, testador.falhas());
    }

    @Test
    void resultadosRegistramServidorQueAtendeu() {
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        testador.testarMesmoAssento("sessao-1", "A1", 20);
        List<ResultadoReserva> resultados = testador.resultados();
        assertEquals(20, resultados.size());
        int conseguiram = 0;
        for (ResultadoReserva resultado : resultados) {
            assertEquals("ct-A", resultado.servidor());
            if (resultado.sucesso()) {
                conseguiram++;
            }
        }
        assertEquals(1, conseguiram);
    }

    @Test
    void nomesDosAssentosSeguemASala() {
        assertEquals("A1", ConcurrencyTester.assento(0));
        assertEquals("A8", ConcurrencyTester.assento(7));
        assertEquals("B1", ConcurrencyTester.assento(8));
        assertEquals("E8", ConcurrencyTester.assento(39));
    }
}
