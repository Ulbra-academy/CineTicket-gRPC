package cineticket.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Teste de concorrência: dispara N threads ao mesmo tempo, cada uma tentando
 * reservar um assento, e conta quantas conseguiram e quantas falharam.
 */
public class ConcurrencyTester {

    private final CinemaClient cinema;
    // AtomicInteger porque várias threads incrementam ao mesmo tempo, sem perder contagem.
    private final AtomicInteger sucessos = new AtomicInteger();
    private final AtomicInteger falhas = new AtomicInteger();
    // Uma entrada por tentativa do ultimo disparo. Varias threads gravam, por isso sincronizada.
    private final List<ResultadoReserva> resultados = Collections.synchronizedList(new ArrayList<ResultadoReserva>());

    // A sala tem fileiras A a E com 8 assentos cada (A1 ... E8).
    private static final String FILEIRAS = "ABCDE";
    private static final int ASSENTOS_POR_FILEIRA = 8;
    public static final int TOTAL_ASSENTOS = FILEIRAS.length() * ASSENTOS_POR_FILEIRA;

    /** Nome do i-ésimo assento da sala: 0 -> A1, 7 -> A8, 8 -> B1 ... 39 -> E8. */
    public static String assento(int i) {
        char fileira = FILEIRAS.charAt((i / ASSENTOS_POR_FILEIRA) % FILEIRAS.length());
        int numero = (i % ASSENTOS_POR_FILEIRA) + 1;
        return "" + fileira + numero;
    }

    public ConcurrencyTester(LoadBalancer balanceador) {
        this.cinema = new CinemaClient(balanceador);
    }

    public int sucessos() {
        return sucessos.get();
    }

    public int falhas() {
        return falhas.get();
    }

    /** Cópia das tentativas do último disparo (uma por thread), com o servidor que atendeu cada uma. */
    public List<ResultadoReserva> resultados() {
        synchronized (resultados) {
            return new ArrayList<ResultadoReserva>(resultados);
        }
    }

    /** N threads disputando o MESMO assento: só uma deve conseguir. */
    public void testarMesmoAssento(String sessao, String assento, int threads) {
        String[] assentos = new String[threads];
        for (int i = 0; i < threads; i++) {
            assentos[i] = assento;
        }
        disparar("mesmo assento " + assento, sessao, assentos);
    }

    /** N threads em assentos DIFERENTES (no máximo 40, o tamanho da sala): todas devem conseguir. */
    public void testarAssentosDiferentes(String sessao, int threads) {
        int quantidade = Math.min(threads, TOTAL_ASSENTOS);
        String[] assentos = new String[quantidade];
        for (int i = 0; i < quantidade; i++) {
            assentos[i] = assento(i);
        }
        disparar("assentos diferentes", sessao, assentos);
    }

    private void disparar(String titulo, final String sessao, final String[] assentos) {
        sucessos.set(0);
        falhas.set(0);
        resultados.clear();
        final CountDownLatch largada = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(assentos.length);
        for (int i = 0; i < assentos.length; i++) {
            final int numero = i + 1;
            final String assento = assentos[i];
            pool.submit(new Runnable() {
                public void run() {
                    esperar(largada);
                    tentarReservar(sessao, assento, "cliente-" + numero);
                }
            });
        }
        largada.countDown(); // libera todas as threads de uma vez
        pool.shutdown();
        aguardar(pool);
        System.out.println("Resultado (" + titulo + "): " + sucessos.get()
                + " conseguiram, " + falhas.get() + " falharam");
    }

    private void tentarReservar(String sessao, String assento, String cliente) {
        ResultadoReserva resultado = cinema.reservarDetalhado(sessao, assento, cliente);
        resultados.add(resultado);
        if (resultado.codigo().equals(ResultadoReserva.CODIGO_SEM_SERVIDOR)) {
            falhas.incrementAndGet();
            System.out.println(cliente + ": " + CinemaClient.SEM_SERVIDOR);
        } else if (resultado.codigo().equals(ResultadoReserva.CODIGO_OK)) {
            contar(resultado.sucesso());
            System.out.println(cliente + " " + assento + " -> [" + resultado.servidor() + "] "
                    + resultado.mensagem());
        } else {
            falhas.incrementAndGet();
            System.out.println(cliente + " " + assento + " -> erro em " + resultado.servidor()
                    + ": " + resultado.codigo());
        }
    }

    private void contar(boolean sucesso) {
        if (sucesso) {
            sucessos.incrementAndGet();
        } else {
            falhas.incrementAndGet();
        }
    }

    private void esperar(CountDownLatch largada) {
        try {
            largada.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void aguardar(ExecutorService pool) {
        try {
            pool.awaitTermination(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}