package cineticket.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.grpc.Status;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class CinemaClientTest {

    private ServidorFalso servidorA;
    private ServidorFalso servidorB;
    private LoadBalancer balanceador;
    private CinemaClient cliente;

    @BeforeEach
    void preparar() throws Exception {
        servidorA = new ServidorFalso("cc-A");
        servidorB = new ServidorFalso("cc-B");
        List<ServerConnection> conexoes = new ArrayList<ServerConnection>();
        conexoes.add(servidorA.conexao());
        conexoes.add(servidorB.conexao());
        balanceador = new LoadBalancer(conexoes);
        cliente = new CinemaClient(balanceador);
    }

    @AfterEach
    void limpar() {
        balanceador.fechar();
        servidorA.fechar();
        servidorB.fechar();
    }

    @Test
    void reservaIdentificaInstanciaQueAtendeu() {
        String tela = cliente.reservar("sessao-1", "A1", "cliente-1");
        assertTrue(tela.contains("[cc-A]"));
        assertTrue(tela.contains("RESERVADO A1"));
    }

    @Test
    void reservasSeguidasAlternamEntreInstancias() {
        String primeira = cliente.reservar("sessao-1", "A1", "cliente-1");
        String segunda = cliente.reservar("sessao-1", "A2", "cliente-1");
        assertTrue(primeira.contains("[cc-A]"));
        assertTrue(segunda.contains("[cc-B]"));
    }

    @Test
    void deadlineEstouradoViraMensagemSemExcecao() {
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        servidorA.demoraMs = 3000;
        String tela = cliente.reservar("sessao-1", "A1", "cliente-1");
        assertTrue(tela.contains("DEADLINE_EXCEEDED"));
    }

    @Test
    void servidorSaudavelMasIndisponivelViraMensagemUnavailable() {
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        servidorA.erro = Status.UNAVAILABLE;
        String reserva = cliente.reservar("sessao-1", "A1", "cliente-1");
        assertTrue(reserva.contains("UNAVAILABLE"));
        assertTrue(reserva.contains("cc-A"));
        assertTrue(cliente.listarAssentos("sessao-1").contains("UNAVAILABLE"));
    }

    @Test
    void servidorDerrubadoENenhumOutroSaudavelGeraMensagem() {
        servidorA.derrubar();
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        assertEquals(CinemaClient.SEM_SERVIDOR, cliente.reservar("sessao-1", "A1", "cliente-1"));
    }

    @Test
    void nenhumServidorSaudavelGeraMensagem() {
        servidorA.saude.setStatus("", ServingStatus.NOT_SERVING);
        servidorB.saude.setStatus("", ServingStatus.NOT_SERVING);
        assertEquals(CinemaClient.SEM_SERVIDOR, cliente.reservar("sessao-1", "A1", "cliente-1"));
        assertEquals(CinemaClient.SEM_SERVIDOR, cliente.listarAssentos("sessao-1"));
    }

    @Test
    void listarAssentosMostraServidorEAssentos() {
        String tela = cliente.listarAssentos("sessao-1");
        assertTrue(tela.contains("[cc-A]"));
        assertTrue(tela.contains("A1 = LIVRE"));
        assertTrue(tela.contains("A2 = cliente-9"));
    }
}