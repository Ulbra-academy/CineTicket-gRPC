package cineticket.server;

import cineticket.grpc.AssentosReply;
import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.grpc.SessaoRequest;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.Map;

/**
 * Serviço de negócio: reservar assento e listar assentos de uma sessão.
 * Toda resposta informa qual instância atendeu.
 */
public class CinemaServiceImpl extends CinemaServiceGrpc.CinemaServiceImplBase {

    /** Atraso do modo lento: maior que o deadline de 2 s do cliente. */
    public static final long ATRASO_LENTO_MS = 3000;

    private final SeatRepository repositorio;
    private final String nomeInstancia;   // ex.: "localhost:50051"
    private final String prefixoLog;      // ex.: "[50051]"

    // volatile: o console muda o valor numa thread e as threads do gRPC leem em outra.
    private volatile boolean lento = false;

    public CinemaServiceImpl(SeatRepository repositorio, String nomeInstancia) {
        this.repositorio = repositorio;
        this.nomeInstancia = nomeInstancia;
        this.prefixoLog = "[" + nomeInstancia.substring(nomeInstancia.indexOf(':') + 1) + "]";
    }

    public void setLento(boolean lento) {
        this.lento = lento;
    }

    public boolean isLento() {
        return lento;
    }

    @Override
    public void reservarAssento(ReservaRequest pedido, StreamObserver<ReservaReply> resposta) {
        esperarSeLento();
        String assento = pedido.getAssento();
        // Se o cliente desistiu (deadline estourado) enquanto esperávamos, não grava a reserva:
        // senão ficaria um assento "fantasma" que o cliente nem sabe que comprou.
        if (Context.current().isCancelled()) {
            System.out.println(prefixoLog + " DESISTIU " + assento + " (deadline do cliente)");
            resposta.onError(Status.CANCELLED.withDescription("cliente desistiu (deadline)").asRuntimeException());
            return;
        }
        try {
            boolean sucesso = false;
            String mensagem;
            if (!Sala.existe(assento)) {
                mensagem = "Assento " + assento + " não existe";
                System.out.println(prefixoLog + " INEXISTENTE " + assento);
            } else if (repositorio.reservar(pedido.getSessao(), assento, pedido.getCliente())) {
                sucesso = true;
                mensagem = "Assento " + assento + " reservado";
                System.out.println(prefixoLog + " RESERVADO " + assento + " para " + pedido.getCliente());
            } else {
                mensagem = "Assento " + assento + " já está ocupado";
                System.out.println(prefixoLog + " OCUPADO " + assento);
            }
            ReservaReply reply = montarResposta(sucesso, mensagem);
            resposta.onNext(reply);
            resposta.onCompleted();
        } catch (RuntimeException e) {
            // Falha fechado: sem o estado central não dá para garantir venda única,
            // então não respondemos "sucesso" nem gravamos localmente.
            System.out.println(prefixoLog + " ESTADO CENTRAL INDISPONÍVEL: " + e.getMessage());
            resposta.onError(Status.UNAVAILABLE.withDescription("estado central indisponível").asRuntimeException());
        }
    }

    @Override
    public void listarAssentos(SessaoRequest pedido, StreamObserver<AssentosReply> resposta) {
        esperarSeLento();
        Map<String, String> reservados = repositorio.listarReservados(pedido.getSessao());
        AssentosReply.Builder resultado = AssentosReply.newBuilder().setServidor(nomeInstancia);
        for (String assento : Sala.todosOsAssentos()) {
            String dono = reservados.get(assento);
            resultado.putAssentos(assento, dono == null ? "LIVRE" : dono);
        }
        System.out.println(prefixoLog + " LISTOU assentos de " + pedido.getSessao());
        resposta.onNext(resultado.build());
        resposta.onCompleted();
    }

    private ReservaReply montarResposta(boolean sucesso, String mensagem) {
        return ReservaReply.newBuilder()
                .setSucesso(sucesso)
                .setMensagem(mensagem)
                .setServidor(nomeInstancia)
                .setTotalReservas(repositorio.totalReservas())
                .build();
    }

    private void esperarSeLento() {
        if (lento) {
            try {
                Thread.sleep(ATRASO_LENTO_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
