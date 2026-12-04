package cineticket.client;

/**
 * Resultado de UMA tentativa de reserva, com o servidor que atendeu.
 *
 * codigo: "OK" quando o servidor respondeu (sucesso ou recusa de negócio);
 * o nome do status gRPC (UNAVAILABLE, DEADLINE_EXCEEDED...) em caso de erro;
 * "SEM_SERVIDOR" quando o balanceador não achou nenhum servidor saudável.
 * totalReservas é -1 quando não houve resposta do servidor.
 */
public record ResultadoReserva(String cliente, String assento, String servidor, boolean sucesso,
                               String codigo, String mensagem, int totalReservas, long tempoMs) {

    public static final String CODIGO_OK = "OK";
    public static final String CODIGO_SEM_SERVIDOR = "SEM_SERVIDOR";
}
