package cineticket.ui;

import java.util.HashMap;
import java.util.Map;

/**
 * Decide quais linhas vão para o painel de log. A grade de assentos é relida a cada 3 s,
 * então os servidores logam "LISTOU assentos" sem parar, e o round-robin repete
 * "pulado: NOT_SERVING" a cada leitura. Essas linhas escondem as reservas e os erros.
 * Regras: leituras (LISTOU) ficam ocultas; uma linha "pulado" igual a outra mostrada há
 * menos de 5 s fica oculta. Com "mostrar tudo", nada é filtrado. Sem Swing (testável).
 */
final class FiltroLog {

    static final long JANELA_REPETICAO_MS = 5000;

    private final Map<String, Long> ultimaExibicao = new HashMap<>();
    private boolean mostrarTudo;
    private int ocultas;

    void mostrarTudo(boolean valor) {
        mostrarTudo = valor;
    }

    int ocultas() {
        return ocultas;
    }

    /** true se a linha deve aparecer no painel. agoraMs = relógio do chamador. */
    boolean deveMostrar(String linha, long agoraMs) {
        if (mostrarTudo) {
            return true;
        }
        if (ehLeitura(linha)) {
            ocultas++;
            return false;
        }
        if (ehRepetitiva(linha)) {
            Long antes = ultimaExibicao.get(linha);
            if (antes != null && agoraMs - antes < JANELA_REPETICAO_MS) {
                ocultas++;
                return false;
            }
            ultimaExibicao.put(linha, agoraMs);
        }
        return true;
    }

    static boolean ehLeitura(String linha) {
        return linha.contains(" LISTOU assentos de ");
    }

    static boolean ehRepetitiva(String linha) {
        return linha.contains(" pulado: ");
    }
}
