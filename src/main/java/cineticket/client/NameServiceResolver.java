package cineticket.client;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import cineticket.grpc.Empty;
import cineticket.grpc.NameServiceGrpc;
import cineticket.grpc.ServerInfo;
import cineticket.grpc.ServerList;
import io.grpc.EquivalentAddressGroup;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.NameResolver;
import io.grpc.Status;

/**
 * Pergunta ao Serviço de Nomes quais servidores existem (GetServers) e entrega
 * os endereços ao canal, que cria uma conexão para cada um.
 * É o papel que o DNS faria; aqui quem sabe os endereços é o nosso Serviço de Nomes.
 */
public class NameServiceResolver extends NameResolver {

    private final String hostNomes;
    private final int portaNomes;
    private ManagedChannel canalDeNomes;
    private Listener2 ouvinte;

    public NameServiceResolver(String hostNomes, int portaNomes) {
        this.hostNomes = hostNomes;
        this.portaNomes = portaNomes;
    }

    @Override
    public String getServiceAuthority() {
        return hostNomes + ":" + portaNomes;
    }

    @Override
    public void start(Listener2 ouvinte) {
        this.ouvinte = ouvinte;
        this.canalDeNomes = ManagedChannelBuilder.forAddress(hostNomes, portaNomes)
                .usePlaintext().build();
        buscarEmOutraThread();
    }

    /** O gRPC chama quando perde conexões e quer uma lista nova. */
    @Override
    public void refresh() {
        buscarEmOutraThread();
    }

    @Override
    public void shutdown() {
        if (canalDeNomes != null) {
            canalDeNomes.shutdownNow();
        }
    }

    // A chamada bloqueia; por isso não roda na thread do próprio canal.
    private void buscarEmOutraThread() {
        Thread thread = new Thread(new Runnable() {
            public void run() {
                buscarServidores();
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private void buscarServidores() {
        try {
            ServerList lista = NameServiceGrpc.newBlockingStub(canalDeNomes)
                    .withDeadlineAfter(2, TimeUnit.SECONDS)
                    .getServers(Empty.getDefaultInstance());
            entregarAoCanal(lista);
        } catch (Exception e) {
            ouvinte.onError(Status.UNAVAILABLE.withDescription(
                    "Serviço de Nomes indisponível: " + e.getMessage()));
        }
    }

    private void entregarAoCanal(ServerList lista) {
        List<EquivalentAddressGroup> enderecos = new ArrayList<>();
        for (ServerInfo servidor : lista.getServersList()) {
            InetSocketAddress endereco = new InetSocketAddress(servidor.getHost(), servidor.getPort());
            enderecos.add(new EquivalentAddressGroup(endereco));
        }
        ouvinte.onResult(ResolutionResult.newBuilder().setAddresses(enderecos).build());
    }
}
