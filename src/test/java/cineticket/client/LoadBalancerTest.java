package cineticket.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class LoadBalancerTest {

    private ServidorFalso servidorA;
    private ServidorFalso servidorB;
    private LoadBalancer balanceador;

    @BeforeEach
    void preparar() throws Exception {
        servidorA = new ServidorFalso("lb-A");
        servidorB = new ServidorFalso("lb-B");
        List<ServerConnection> conexoes = new ArrayList<ServerConnection>();
        conexoes.add(servidorA.conexao());
        conexoes.add(servidorB.conexao());
        balanceador = new LoadBalancer(conexoes);
    }

    @AfterEach
    void limpar() {
        balanceador.fechar();
        servidorA.fechar();
        servidorB.fechar();
    }

    @Test
    void alternaEntreOsDoisServidores() {
        assertEquals("lb-A", balanceador.proximoServidorSaudavel().nome());
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
        assertEquals("lb-A", balanceador.proximoServidorSaudavel().nome());
    }

    @Test
    void pulaServidorNotServing() {
        servidorA.saude.setStatus("", ServingStatus.NOT_SERVING);
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
    }

    @Test
    void voltaAoRodizioQuandoServidorVoltaAServing() {
        servidorA.saude.setStatus("", ServingStatus.NOT_SERVING);
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome()); // A pulado, indice segue para B
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
        servidorA.saude.setStatus("", ServingStatus.SERVING);
        assertEquals("lb-A", balanceador.proximoServidorSaudavel().nome());
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
    }

    @Test
    void devolveNullQuandoTodosEstaoForaDoAr() {
        servidorA.saude.setStatus("", ServingStatus.NOT_SERVING);
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        assertNull(balanceador.proximoServidorSaudavel());
    }

    @Test
    void pulaServidorFechado() {
        servidorA.derrubar();
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
        assertEquals("lb-B", balanceador.proximoServidorSaudavel().nome());
    }

    @Test
    void listaVaziaDevolveNull() {
        LoadBalancer vazio = new LoadBalancer(new ArrayList<ServerConnection>());
        assertNull(vazio.proximoServidorSaudavel());
    }
}