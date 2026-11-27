package cineticket.client;

import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import io.grpc.StatusRuntimeException;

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

    private final LoadBalancer balanceador;
    // AtomicInteger porque várias threads incrementam ao mesmo tempo, sem perder contagem.
    private final AtomicInteger sucessos = new AtomicInteger();
    private final AtomicInteger falhas = new AtomicInteger();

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
        this.balanceador = balanceador;
    }

    public int sucessos() {
        return sucessos.get();
    }

    public int falhas() {
        return falhas.get();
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
        ServerConnection servidor = balanceador.proximoServidorSaudavel();
        if (servidor == null) {
            falhas.incrementAndGet();
            System.out.println(cliente + ": " + CinemaClient.SEM_SERVIDOR);
            return;
        }
        try {
            ReservaReply resposta = servidor.cinema()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .reservarAssento(ReservaRequest.newBuilder()
                            .setSessao(sessao).setAssento(assento).setCliente(cliente).build());
            contar(resposta.getSucesso());
            System.out.println(cliente + " " + assento + " -> [" + resposta.getServidor() + "] "
                    + resposta.getMensagem());
        } catch (StatusRuntimeException e) {
            falhas.incrementAndGet();
            System.out.println(cliente + " " + assento + " -> erro em " + servidor.nome()
                    + ": " + e.getStatus().getCode());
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