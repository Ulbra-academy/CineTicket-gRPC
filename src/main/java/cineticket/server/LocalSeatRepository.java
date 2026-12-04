package cineticket.server;

import java.util.HashMap;
import java.util.Map;

/**
 * Guarda as reservas na memória da própria instância.
 * Cada instância do servidor tem o seu estado (não é compartilhado entre processos).
 */
public class LocalSeatRepository implements SeatRepository {

    // chave "sessao:assento" -> nome do cliente
    private final Map<String, String> reservas = new HashMap<>();
    private int total = 0;

    // synchronized: verificar "está livre?" e gravar precisam ser um passo só.
    // Sem isso, duas threads veriam o assento livre e as duas reservariam.
    // ATENÇÃO: isso é atômico só nesta JVM. Com duas instâncias (dois processos), cada uma
    // tem o seu lock e as duas podem vender o mesmo assento. Para venda única entre
    // instâncias, use o RedisSeatRepository (--redis).
    @Override
    public synchronized boolean reservar(String sessao, String assento, String cliente) {
        String chave = sessao + ":" + assento;
        if (reservas.containsKey(chave)) {
            return false;
        }
        reservas.put(chave, cliente);
        total++;
        return true;
    }

    // synchronized: o HashMap não é seguro para leitura enquanto outra thread escreve.
    @Override
    public synchronized Map<String, String> listarReservados(String sessao) {
        String prefixo = sessao + ":";
        Map<String, String> resultado = new HashMap<>();
        for (Map.Entry<String, String> reserva : reservas.entrySet()) {
            if (reserva.getKey().startsWith(prefixo)) {
                resultado.put(reserva.getKey().substring(prefixo.length()), reserva.getValue());
            }
        }
        return resultado;
    }

    // synchronized: garante ler o valor mais recente do contador (visibilidade entre threads).
    @Override
    public synchronized int totalReservas() {
        return total;
    }
}
