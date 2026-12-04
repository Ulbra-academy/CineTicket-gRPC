package cineticket.client;

import cineticket.grpc.AssentosReply;
import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.SessaoRequest;
import cineticket.server.Sala;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import io.grpc.stub.StreamObserver;

import java.util.HashSet;
import java.util.Set;

/**
 * Apoio dos testes: servidor de cinema falso, in-process, que responde com o próprio nome.
 * Aceita a primeira reserva de cada assento e recusa as seguintes.
 */
public class ServidorFalso {

    public final String nome;
    public final HealthStatusManager saude = new HealthStatusManager();
    public volatile long demoraMs = 0;
    /** Se não for null, as chamadas de negócio falham com este status (a saúde continua SERVING). */
    public volatile Status erro = null;
    private final Server servidor;
    private final ManagedChannel canal;
    private final Set<String> ocupados = new HashSet<String>();

    public ServidorFalso(String nome) throws Exception {
        this.nome = nome;
        this.servidor = InProcessServerBuilder.forName(nome)
                .directExecutor()
                .addService(new CinemaFalso())
                .addService(saude.getHealthService())
                .build().start();
        this.canal = InProcessChannelBuilder.forName(nome).directExecutor().build();
    }

    public ServerConnection conexao() {
        return new ServerConnection(nome, canal);
    }

    /** Derruba o servidor, como se a instância tivesse morrido. */
    public void derrubar() {
        servidor.shutdownNow();
    }

    public void fechar() {
        canal.shutdownNow();
        servidor.shutdownNow();
    }

    /** Tenta ocupar e lê o total no MESMO bloco synchronized, para o número ser coerente. */
    private synchronized Tentativa ocupar(String assento) {
        boolean ok = ocupados.add(assento);
        return new Tentativa(ok, ocupados.size());
    }

    private record Tentativa(boolean ok, int total) {
    }

    private synchronized int totalReservas() {
        return ocupados.size();
    }

    private class CinemaFalso extends CinemaServiceGrpc.CinemaServiceImplBase {
        @Override
        public void reservarAssento(ReservaRequest pedido, StreamObserver<ReservaReply> resposta) {
            if (erro != null) {
                resposta.onError(erro.asRuntimeException());
                return;
            }
            dormir();
            String assento = pedido.getAssento();
            if (!Sala.existe(assento)) {
                resposta.onNext(ReservaReply.newBuilder().setSucesso(false)
                        .setMensagem("INEXISTENTE " + assento)
                        .setServidor(nome).setTotalReservas(totalReservas()).build());
                resposta.onCompleted();
                return;
            }
            Tentativa tentativa = ocupar(assento);
            resposta.onNext(ReservaReply.newBuilder().setSucesso(tentativa.ok())
                    .setMensagem(tentativa.ok() ? "RESERVADO " + assento : "OCUPADO " + assento)
                    .setServidor(nome).setTotalReservas(tentativa.total()).build());
            resposta.onCompleted();
        }

        @Override
        public void listarAssentos(SessaoRequest pedido, StreamObserver<AssentosReply> resposta) {
            if (erro != null) {
                resposta.onError(erro.asRuntimeException());
                return;
            }
            resposta.onNext(AssentosReply.newBuilder().setServidor(nome)
                    .putAssentos("A1", "LIVRE").putAssentos("A2", "cliente-9").build());
            resposta.onCompleted();
        }

        private void dormir() {
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}