package cineticket.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;

/** Testa o RedisSeatRepository. Só roda se houver um Redis em localhost:6379. */
class RedisSeatRepositoryTest {

    private String sessao;
    private RedisSeatRepository instancia1;
    private RedisSeatRepository instancia2;
    private JedisPooled limpeza;

    @BeforeEach
    void prepararSeHouverRedis() {
        Assumptions.assumeTrue(existeRedis(), "Redis não encontrado em localhost:6379");
        // Sessão única: o teste nunca mexe em chaves de outras sessões.
        sessao = "teste-" + System.nanoTime();
        instancia1 = new RedisSeatRepository("localhost", 6379);
        instancia2 = new RedisSeatRepository("localhost", 6379);
        limpeza = new JedisPooled("localhost", 6379);
    }

    @AfterEach
    void apagarChavesDoTeste() {
        if (limpeza == null) {
            return;
        }
        ScanResult<String> pagina = limpeza.scan(ScanParams.SCAN_POINTER_START,
                new ScanParams().match("assento:" + sessao + ":*").count(1000));
        for (String chave : pagina.getResult()) {
            limpeza.del(chave);
        }
        limpeza.close();
        instancia1.fechar();
        instancia2.fechar();
    }

    @Test
    void mesmoAssentoEmDuasInstanciasReservaUmaVezSo() {
        boolean primeira = instancia1.reservar(sessao, "A1", "cliente-1");
        boolean segunda = instancia2.reservar(sessao, "A1", "cliente-2");

        assertTrue(primeira);
        assertFalse(segunda);
    }

    @Test
    void outraInstanciaEnxergaAReservaFeita() {
        instancia1.reservar(sessao, "B2", "cliente-1");

        Map<String, String> reservados = instancia2.listarReservados(sessao);

        assertEquals(1, reservados.size());
        assertEquals("cliente-1", reservados.get("B2"));
    }

    @Test
    void contadorSoSobeQuandoAReservaDaCerto() {
        int antes = instancia1.totalReservas();

        instancia1.reservar(sessao, "C3", "cliente-1");
        instancia2.reservar(sessao, "C3", "cliente-2"); // falha, não conta

        assertEquals(antes + 1, instancia2.totalReservas());
    }

    @Test
    void muitasThreadsEmDuasInstanciasDisputandoOMesmoAssentoDaoUmSucesso() throws Exception {
        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            // Metade das threads usa uma instância, metade usa a outra.
            final RedisSeatRepository repositorio = (i % 2 == 0) ? instancia1 : instancia2;
            final String cliente = "cliente-" + i;
            resultados.add(pool.submit(new Callable<Boolean>() {
                public Boolean call() throws Exception {
                    largada.await(); // todas começam juntas
                    return repositorio.reservar(sessao, "D4", cliente);
                }
            }));
        }
        largada.countDown();

        int sucessos = 0;
        for (Future<Boolean> resultado : resultados) {
            if (resultado.get()) {
                sucessos++;
            }
        }
        pool.shutdown();

        assertEquals(1, sucessos);
    }

    @Test
    void contadorBateComReservasSobConcorrencia() throws Exception {
        // O contador é global no Redis (não por sessão): conta a diferença antes/depois.
        List<String> assentos = Sala.todosOsAssentos();
        int antes = instancia1.totalReservas();
        ExecutorService pool = Executors.newFixedThreadPool(assentos.size());
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();

        for (int i = 0; i < assentos.size(); i++) {
            final RedisSeatRepository repositorio = (i % 2 == 0) ? instancia1 : instancia2;
            final String assento = assentos.get(i);
            final String cliente = "cliente-" + i;
            resultados.add(pool.submit(new Callable<Boolean>() {
                public Boolean call() throws Exception {
                    largada.await();
                    return repositorio.reservar(sessao, assento, cliente);
                }
            }));
        }
        largada.countDown();

        int sucessos = 0;
        for (Future<Boolean> resultado : resultados) {
            if (resultado.get()) {
                sucessos++;
            }
        }
        pool.shutdown();

        assertEquals(assentos.size(), sucessos);
        assertEquals(antes + assentos.size(), instancia2.totalReservas());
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
