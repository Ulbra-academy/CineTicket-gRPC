package cineticket.server;

import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.protobuf.services.HealthStatusManager;
import java.util.Scanner;

/**
 * Console do servidor: lê comandos digitados (off, on, lento, normal, status, sair)
 * e age sobre o health check e o modo lento.
 */
public class ServerConsole {

    private final HealthStatusManager saude;
    private final CinemaServiceImpl servico;
    private final Runnable aoSair;
    private ServingStatus statusAtual = ServingStatus.SERVING;

    public ServerConsole(HealthStatusManager saude, CinemaServiceImpl servico, Runnable aoSair) {
        this.saude = saude;
        this.servico = servico;
        this.aoSair = aoSair;
    }

    /** Lê comandos do teclado numa thread própria, para não bloquear o main. */
    public void iniciar() {
        Thread thread = new Thread(() -> lerComandos());
        thread.setDaemon(true);
        thread.start();
    }

    private void lerComandos() {
        System.out.println("Comandos: off | on | lento | normal | status | sair");
        Scanner teclado = new Scanner(System.in);
        while (teclado.hasNextLine()) {
            System.out.println(executar(teclado.nextLine()));
        }
    }

    /** Executa um comando e devolve a mensagem para mostrar ao operador. */
    public String executar(String comando) {
        String texto = comando.trim().toLowerCase();
        if (texto.equals("off")) {
            return mudarStatus(ServingStatus.NOT_SERVING);
        } else if (texto.equals("on")) {
            return mudarStatus(ServingStatus.SERVING);
        } else if (texto.equals("lento")) {
            servico.setLento(true);
            return "Modo lento LIGADO (cada chamada demora " + CinemaServiceImpl.ATRASO_LENTO_MS + " ms)";
        } else if (texto.equals("normal")) {
            servico.setLento(false);
            return "Modo lento DESLIGADO";
        } else if (texto.equals("status")) {
            return "Saúde: " + statusAtual + " | lento: " + servico.isLento();
        } else if (texto.equals("sair")) {
            aoSair.run();
            return "Encerrando...";
        }
        return "Comando desconhecido: " + comando;
    }

    private String mudarStatus(ServingStatus novo) {
        statusAtual = novo;
        saude.setStatus("", novo);
        return "Saúde agora: " + novo;
    }
}
