package cineticket.client;

import cineticket.grpc.Empty;
import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.ServerInfo;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.StatusRuntimeException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Pergunta ao Serviço de Nomes quais servidores de cinema estão ativos.
 * Se o Serviço de Nomes não responder, devolve lista vazia (o cliente não cai).
 */
public class NameServiceClient {

    private final ManagedChannel canal;
    private final NameServiceGrpc.NameServiceBlockingStub stub;

    /** Conecta no Serviço de Nomes, ex.: "localhost:50050". */
    public NameServiceClient(String endereco) {
        this(ManagedChannelBuilder.forTarget(endereco).usePlaintext().build());
    }

    /** Usado nos testes, com um canal in-process pronto. */
    public NameServiceClient(ManagedChannel canal) {
        this.canal = canal;
        this.stub = NameServiceGrpc.newBlockingStub(canal);
    }

    public List<ServerInfo> buscarServidores() {
        try {
            return new ArrayList<ServerInfo>(
                    stub.withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                            .getServers(Empty.getDefaultInstance()).getServersList());
        } catch (StatusRuntimeException e) {
            System.out.println("Não foi possível consultar o Serviço de Nomes: "
                    + e.getStatus().getCode());
            return new ArrayList<ServerInfo>();
        }
    }

    public void fechar() {
        canal.shutdownNow();
    }
}