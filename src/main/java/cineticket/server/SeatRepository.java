package cineticket.server;

import java.util.Map;

/**
 * Onde ficam guardados os assentos reservados.
 *
 * Duas implementações:
 * - LocalSeatRepository: memória da própria instância (cada instância tem o seu estado).
 * - RedisSeatRepository: Redis compartilhado (estado global do cluster, bônus).
 */
public interface SeatRepository {

    /** Tenta reservar o assento. Retorna true se conseguiu, false se já estava reservado. */
    boolean reservar(String sessao, String assento, String cliente);

    /** Assentos reservados da sessão: assento -> cliente. */
    Map<String, String> listarReservados(String sessao);

    /** Quantas reservas já foram feitas com sucesso. */
    int totalReservas();

    /** Libera recursos (conexões). Padrão: nada a fazer; o Redis sobrescreve. */
    default void fechar() {
    }
}
