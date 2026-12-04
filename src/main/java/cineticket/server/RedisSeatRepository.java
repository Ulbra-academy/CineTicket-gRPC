package cineticket.server;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;

/**
 * Guarda as reservas no Redis, que é compartilhado por todas as instâncias do servidor.
 *
 * Por que não basta o "synchronized" (como no LocalSeatRepository)?
 * O synchronized só trava threads DENTRO de uma mesma JVM. Duas instâncias do
 * servidor são dois processos, cada um com seu próprio lock: os dois poderiam
 * ver o assento livre ao mesmo tempo e reservar os dois.
 *
 * Por que o SET ... NX resolve? O Redis executa um comando de cada vez, então
 * "grave só se a chave NÃO existir" é uma operação atômica: só um processo
 * recebe OK, todos os outros recebem null.
 */
public class RedisSeatRepository implements SeatRepository {

    private static final String PREFIXO = "assento:";
    private static final String CONTADOR = "reservas:total";

    private final JedisPooled redis;

    public RedisSeatRepository(String host, int porta) {
        this.redis = new JedisPooled(host, porta);
    }

    /**
     * Grava a reserva e soma o contador numa única operação atômica no Redis.
     *
     * Por que um script Lua e não SET NX + INCR separados? Eram dois comandos: uma queda
     * (ou outro processo) entre eles deixaria o contador errado. O Redis executa um script
     * inteiro sem intercalar outros comandos, então ou o assento e o contador são gravados
     * juntos, ou nada é gravado. O SET ... NX continua garantindo que só uma instância
     * consiga o assento; o INCR só roda quando o SET funcionou.
     */
    private static final String SCRIPT_RESERVAR =
            "if redis.call('SET', KEYS[1], ARGV[1], 'NX') then "
            + "redis.call('INCR', KEYS[2]) return 1 end return 0";

    @Override
    public boolean reservar(String sessao, String assento, String cliente) {
        String chave = PREFIXO + sessao + ":" + assento;
        Object resposta = redis.eval(SCRIPT_RESERVAR, List.of(chave, CONTADOR), List.of(cliente));
        return Long.valueOf(1).equals(resposta);
    }

    @Override
    public Map<String, String> listarReservados(String sessao) {
        String prefixoDaSessao = PREFIXO + sessao + ":";
        Map<String, String> reservados = new HashMap<>();
        // SCAN percorre aos poucos (o KEYS travaria o Redis se houvesse muitas chaves).
        ScanParams parametros = new ScanParams().match(prefixoDaSessao + "*").count(100);
        String cursor = ScanParams.SCAN_POINTER_START;
        do {
            ScanResult<String> pagina = redis.scan(cursor, parametros);
            for (String chave : pagina.getResult()) {
                String assento = chave.substring(prefixoDaSessao.length());
                reservados.put(assento, redis.get(chave));
            }
            cursor = pagina.getCursor();
        } while (!cursor.equals(ScanParams.SCAN_POINTER_START));
        return reservados;
    }

    @Override
    public int totalReservas() {
        String valor = redis.get(CONTADOR);
        if (valor == null) {
            return 0;
        }
        return Integer.parseInt(valor);
    }

    /** Fecha as conexões com o Redis. */
    @Override
    public void fechar() {
        redis.close();
    }
}
