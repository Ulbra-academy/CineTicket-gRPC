package cineticket.nameservice;

import io.grpc.Server;
import io.grpc.ServerBuilder;

/**
 * Programa principal do Serviço de Nomes: sobe o servidor gRPC (porta 50050 por padrão)
 * e fica esperando chamadas até o processo ser encerrado.
 */
public class NameServiceServer {

    private static final int PORTA_PADRAO = 50050;

    public static void main(String[] args) throws Exception {
        int porta = PORTA_PADRAO;
        if (args.length > 0) {
            porta = Integer.parseInt(args[0]);
        }

        ServerRegistry registro = new ServerRegistry();
        Server servidor = ServerBuilder.forPort(porta)
                .addService(new NameServiceImpl(registro))
                .build()
                .start();

        System.out.println("[NOMES] Serviço de Nomes no ar na porta " + porta);
        servidor.awaitTermination();
    }
}
