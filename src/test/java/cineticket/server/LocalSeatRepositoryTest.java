package cineticket.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LocalSeatRepositoryTest {

    @Test
    void reservaAssentoLivre() {
        LocalSeatRepository repositorio = new LocalSeatRepository();

        assertTrue(repositorio.reservar("sessao-1", "A1", "cliente-1"));
        assertEquals(1, repositorio.totalReservas());
    }

    @Test
    void naoReservaAssentoJaOcupado() {
        LocalSeatRepository repositorio = new LocalSeatRepository();
        repositorio.reservar("sessao-1", "A1", "cliente-1");

        assertFalse(repositorio.reservar("sessao-1", "A1", "cliente-2"));
        assertEquals(1, repositorio.totalReservas());
    }

    @Test
    void mesmoAssentoEmOutraSessaoEhLivre() {
        LocalSeatRepository repositorio = new LocalSeatRepository();
        repositorio.reservar("sessao-1", "A1", "cliente-1");

        assertTrue(repositorio.reservar("sessao-2", "A1", "cliente-2"));
    }

    @Test
    void listaSoOsReservadosDaSessao() {
        LocalSeatRepository repositorio = new LocalSeatRepository();
        repositorio.reservar("sessao-1", "A1", "cliente-1");
        repositorio.reservar("sessao-2", "B2", "cliente-2");

        Map<String, String> reservados = repositorio.listarReservados("sessao-1");

        assertEquals(1, reservados.size());
        assertEquals("cliente-1", reservados.get("A1"));
    }

    @Test
    void cemThreadsNoMesmoAssentoSoUmaConsegue() throws Exception {
        LocalSeatRepository repositorio = new LocalSeatRepository();
        int threads = 100;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        CountDownLatch chegada = new CountDownLatch(threads);
        AtomicInteger sucessos = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            String cliente = "cliente-" + i;
            pool.submit(() -> {
                esperar(largada);
                if (repositorio.reservar("sessao-1", "A1", cliente)) {
                    sucessos.incrementAndGet();
                }
                chegada.countDown();
            });
        }
        largada.countDown();
        chegada.await(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(1, sucessos.get());
        assertEquals(1, repositorio.totalReservas());
    }

    @Test
    void quarentaThreadsEmAssentosDiferentesContamQuarenta() throws Exception {
        LocalSeatRepository repositorio = new LocalSeatRepository();
        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        CountDownLatch chegada = new CountDownLatch(threads);

        for (int i = 0; i < threads; i++) {
            String assento = Sala.todosOsAssentos().get(i);
            pool.submit(() -> {
                esperar(largada);
                repositorio.reservar("sessao-1", assento, "cliente-" + assento);
                chegada.countDown();
            });
        }
        largada.countDown();
        chegada.await(10, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(40, repositorio.totalReservas());
        assertEquals(40, repositorio.listarReservados("sessao-1").size());
    }

    private static void esperar(CountDownLatch largada) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
