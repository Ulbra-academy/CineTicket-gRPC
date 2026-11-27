package cineticket.server;

import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.ServerInfo;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;

/**
 * Cliente do Serviço de Nomes usado pelo servidor de cinema:
 * registra a instância ao subir e remove ao sair. Falha vira log, não derruba o servidor.
 */
public class NameServiceRegistrar {

    private static final int DEADLINE_SEGUNDOS = 2;

    private final ManagedChannel canal;
    private final ServerInfo instancia;
    private final String prefixoLog;

    public NameServiceRegistrar(String enderecoNomes, String host, int porta) {
        this.canal = ManagedChannelBuilder.forTarget(enderecoNomes).usePlaintext().build();
        this.instancia = ServerInfo.newBuilder().setHost(host).setPort(porta).build();
        this.prefixoLog = "[" + porta + "]";
    }

    public void registrar() {
        try {
            comDeadline().registerServer(instancia);
            System.out.println(prefixoLog + " registrado no Serviço de Nomes");
        } catch (StatusRuntimeException e) {
            System.out.println(prefixoLog + " AVISO: Serviço de Nomes indisponível (" + e.getStatus().getCode() + ")");
        }
    }

    public void remover() {
        try {
            comDeadline().unregisterServer(instancia);
            System.out.println(prefixoLog + " removido do Serviço de Nomes");
        } catch (StatusRuntimeException e) {
            System.out.println(prefixoLog + " AVISO: não consegui remover do Serviço de Nomes (" + e.getStatus().getCode() + ")");
        }
    }

    public void fechar() {
        canal.shutdownNow();
    }

    private NameServiceGrpc.NameServiceBlockingStub comDeadline() {
        return NameServiceGrpc.newBlockingStub(canal).withDeadlineAfter(DEADLINE_SEGUNDOS, TimeUnit.SECONDS);
    }
}
