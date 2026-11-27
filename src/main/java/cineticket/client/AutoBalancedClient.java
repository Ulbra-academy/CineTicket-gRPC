package cineticket.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import cineticket.grpc.CinemaServiceGrpc;
import cineticket.grpc.ReservaReply;
import cineticket.grpc.ReservaRequest;
import cineticket.server.Sala;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;

/**
 * Cliente alternativo (EX2): quem balanceia e confere a saúde dos servidores é o
 * próprio gRPC, não o nosso código. Há UM único canal para "nomes://host:porta".
 * Não substitui o cliente manual (CinemaClient + LoadBalancer).
 *
 * Como o health check automático é ativado (grpc-java 1.85 + grpc-services):
 * nada explícito no código. Basta o service config trazer "healthCheckConfig";
 * o gRPC então abre sozinho o stream Health/Watch para cada servidor e só envia
 * chamadas aos que estão SERVING. O servidor precisa ter o serviço de health
 * registrado (HealthStatusManager), e o grpc-services deve estar no classpath.
 */
public class AutoBalancedClient {

    /** Cria o canal único: resolvedor "nomes", round_robin e health check automático. */
    public static ManagedChannel criarCanal(String enderecoNomes) {
        NameServiceResolverProvider.registrar();
        return ManagedChannelBuilder.forTarget("nomes://" + enderecoNomes)
                .defaultServiceConfig(configuracaoDoServico())
                .usePlaintext()
                .build();
    }

    // Equivale ao JSON: {"loadBalancingConfig":[{"round_robin":{}}],
    //                    "healthCheckConfig":{"serviceName":""}}
    private static Map<String, Object> configuracaoDoServico() {
        Map<String, Object> roundRobin = new HashMap<>();
        roundRobin.put("round_robin", new HashMap<String, Object>());
        List<Object> politicas = new ArrayList<>();
        politicas.add(roundRobin);

        // serviceName vazio = saúde do servidor como um todo
        Map<String, Object> saude = new HashMap<>();
        saude.put("serviceName", "");

        Map<String, Object> configuracao = new HashMap<>();
        configuracao.put("loadBalancingConfig", politicas);
        configuracao.put("healthCheckConfig", saude);
        return configuracao;
    }

    public static void main(String[] args) throws Exception {
        String enderecoNomes = "localhost:50050";
        if (args.length > 0) {
            enderecoNomes = args[0];
        }
        int quantidade = 10;
        if (args.length > 1) {
            quantidade = Integer.parseInt(args[1]);
        }

        ManagedChannel canal = criarCanal(enderecoNomes);
        CinemaServiceGrpc.CinemaServiceBlockingStub stub = CinemaServiceGrpc.newBlockingStub(canal);
        List<String> assentos = Sala.todosOsAssentos();

        for (int i = 0; i < quantidade; i++) {
            String assento = assentos.get(i % assentos.size());
            ReservaRequest pedido = ReservaRequest.newBuilder()
                    .setSessao("sessao-1").setAssento(assento).setCliente("auto-" + i).build();
            ReservaReply resposta = stub.withWaitForReady()
                    .withDeadlineAfter(5, TimeUnit.SECONDS).reservarAssento(pedido);
            System.out.println(assento + " -> " + resposta.getMensagem()
                    + " (atendido por " + resposta.getServidor() + ")");
        }

        canal.shutdownNow();
        canal.awaitTermination(2, TimeUnit.SECONDS);
    }
}
