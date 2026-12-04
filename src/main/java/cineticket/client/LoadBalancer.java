package cineticket.client;

import io.grpc.StatusRuntimeException;
import io.grpc.health.v1.HealthCheckRequest;
import io.grpc.health.v1.HealthCheckResponse;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Round-robin manual: a cada chamada devolve o próximo servidor que responde
 * SERVING no Health Check, pulando (e avisando) os que não estão saudáveis.
 */
public class LoadBalancer {

    private final List<ServerConnection> servidores;
    private int indice = 0;

    public LoadBalancer(List<ServerConnection> servidores) {
        this.servidores = new ArrayList<ServerConnection>(servidores);
    }

    /**
     * Região crítica mínima: só o avanço do índice. Sem isso, duas threads poderiam
     * ler o mesmo valor e mandar duas requisições para o mesmo servidor.
     */
    private synchronized int avancarIndice() {
        int atual = indice;
        indice = (indice + 1) % servidores.size();
        return atual;
    }

    /** Devolve o próximo servidor saudável, ou null se nenhum estiver. */
    public ServerConnection proximoServidorSaudavel() {
        // Uma única avançada do índice por chamada: se cada tentativa avançasse o índice,
        // outra thread poderia "roubar" a posição entre as tentativas e esta thread só
        // revisitaria o servidor fora do ar, devolvendo null com um servidor saudável.
        if (servidores.isEmpty()) {
            return null;
        }
        int inicio = avancarIndice();
        for (int tentativa = 0; tentativa < servidores.size(); tentativa++) {
            ServerConnection candidato = servidores.get((inicio + tentativa) % servidores.size());
            // O Health.Check (rede, até 2 s) fica FORA do synchronized para não travar as outras threads.
            String motivo = motivoDeNaoEstarSaudavel(candidato);
            if (motivo == null) {
                return candidato;
            }
            System.out.println("[CLIENTE] servidor " + candidato.nome() + " pulado: " + motivo);
        }
        return null;
    }

    /** Devolve null se o servidor está SERVING; senão o motivo (NOT_SERVING, UNAVAILABLE...). */
    private String motivoDeNaoEstarSaudavel(ServerConnection servidor) {
        try {
            HealthCheckResponse resposta = servidor.saude()
                    .withDeadlineAfter(ServerConnection.PRAZO_SEGUNDOS, TimeUnit.SECONDS)
                    .check(HealthCheckRequest.getDefaultInstance());
            if (resposta.getStatus() == HealthCheckResponse.ServingStatus.SERVING) {
                return null;
            }
            return resposta.getStatus().name();
        } catch (StatusRuntimeException e) {
            return e.getStatus().getCode().name();
        }
    }

    public List<ServerConnection> servidores() {
        return new ArrayList<ServerConnection>(servidores);
    }

    public void fechar() {
        for (ServerConnection servidor : servidores) {
            servidor.fechar();
        }
    }
}