package cineticket.client;

import cineticket.grpc.AssentosReply;
import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.SessaoRequest;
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

    private synchronized boolean ocupar(String assento) {
        return ocupados.add(assento);
    }

    private class CinemaFalso extends CinemaServiceGrpc.CinemaServiceImplBase {
        @Override
        public void reservarAssento(ReservaRequest pedido, StreamObserver<ReservaReply> resposta) {
            if (erro != null) {
                resposta.onError(erro.asRuntimeException());
                return;
            }
            dormir();
            boolean ok = ocupar(pedido.getAssento());
            resposta.onNext(ReservaReply.newBuilder().setSucesso(ok)
                    .setMensagem(ok ? "RESERVADO " + pedido.getAssento() : "OCUPADO " + pedido.getAssento())
                    .setServidor(nome).setTotalReservas(ocupados.size()).build());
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