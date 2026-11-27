package cineticket.nameservice;

import cineticket.grpc.Empty;
import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.RegisterReply;
import cineticket.grpc.ServerInfo;
import cineticket.grpc.ServerList;
import io.grpc.stub.StreamObserver;

import java.util.List;

/**
 * Implementação do serviço gRPC NameService: recebe as chamadas dos servidores
 * (registrar/remover) e dos clientes (listar) e repassa para o ServerRegistry.
 */
public class NameServiceImpl extends NameServiceGrpc.NameServiceImplBase {

    private final ServerRegistry registro;

    public NameServiceImpl(ServerRegistry registro) {
        this.registro = registro;
    }

    @Override
    public void registerServer(ServerInfo servidor, StreamObserver<RegisterReply> resposta) {
        boolean novo = registro.registrar(servidor);
        if (novo) {
            System.out.println("[NOMES] instância " + nome(servidor) + " registrada");
        } else {
            System.out.println("[NOMES] instância " + nome(servidor) + " já estava registrada");
        }
        responder(resposta, true);
    }

    @Override
    public void unregisterServer(ServerInfo servidor, StreamObserver<RegisterReply> resposta) {
        boolean removido = registro.remover(servidor);
        if (removido) {
            System.out.println("[NOMES] instância " + nome(servidor) + " removida");
        } else {
            System.out.println("[NOMES] instância " + nome(servidor) + " não estava registrada");
        }
        responder(resposta, removido);
    }

    @Override
    public void getServers(Empty pedido, StreamObserver<ServerList> resposta) {
        List<ServerInfo> servidores = registro.listar();
        ServerList lista = ServerList.newBuilder().addAllServers(servidores).build();
        System.out.println("[NOMES] lista pedida: " + servidores.size() + " instância(s)");
        resposta.onNext(lista);
        resposta.onCompleted();
    }

    private void responder(StreamObserver<RegisterReply> resposta, boolean ok) {
        resposta.onNext(RegisterReply.newBuilder().setOk(ok).build());
        resposta.onCompleted();
    }

    private String nome(ServerInfo servidor) {
        return servidor.getHost() + ":" + servidor.getPort();
    }
}
