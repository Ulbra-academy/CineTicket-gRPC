package cineticket.nameservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cineticket.grpc.ServerInfo;
import java.util.List;
import org.junit.jupiter.api.Test;

class ServerRegistryTest {

    private ServerInfo servidor(int porta) {
        return ServerInfo.newBuilder().setHost("localhost").setPort(porta).build();
    }

    @Test
    void registrarAdicionaNaLista() {
        ServerRegistry registro = new ServerRegistry();

        assertTrue(registro.registrar(servidor(50051)));

        assertEquals(1, registro.listar().size());
    }

    @Test
    void registrarDuplicadoEhIgnorado() {
        ServerRegistry registro = new ServerRegistry();
        registro.registrar(servidor(50051));

        assertFalse(registro.registrar(servidor(50051)));

        assertEquals(1, registro.listar().size());
    }

    @Test
    void removerTiraDaLista() {
        ServerRegistry registro = new ServerRegistry();
        registro.registrar(servidor(50051));
        registro.registrar(servidor(50052));

        assertTrue(registro.remover(servidor(50051)));

        List<ServerInfo> lista = registro.listar();
        assertEquals(1, lista.size());
        assertEquals(50052, lista.get(0).getPort());
    }

    @Test
    void removerInexistenteDevolveFalse() {
        ServerRegistry registro = new ServerRegistry();

        assertFalse(registro.remover(servidor(50051)));
    }

    @Test
    void listarDevolveCopia() {
        ServerRegistry registro = new ServerRegistry();
        registro.registrar(servidor(50051));

        List<ServerInfo> copia = registro.listar();
        copia.clear();

        assertEquals(1, registro.listar().size());
    }

    @Test
    void variasThreadsRegistrandoNaoPerdemNenhum() throws InterruptedException {
        final ServerRegistry registro = new ServerRegistry();
        int total = 100;
        Thread[] threads = new Thread[total];

        for (int i = 0; i < total; i++) {
            final int porta = 50000 + i;
            threads[i] = new Thread(new Runnable() {
                public void run() {
                    registro.registrar(servidor(porta));
                }
            });
        }
        for (int i = 0; i < total; i++) {
            threads[i].start();
        }
        for (int i = 0; i < total; i++) {
            threads[i].join();
        }

        assertEquals(total, registro.listar().size());
    }
}
