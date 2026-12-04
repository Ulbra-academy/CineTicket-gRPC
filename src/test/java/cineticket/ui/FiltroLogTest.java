package cineticket.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FiltroLogTest {

    private static final String LISTOU = "[50051] LISTOU assentos de sessao-1";
    private static final String PULADO = "[CLIENTE] servidor localhost:50051 pulado: NOT_SERVING";

    @Test
    void leituraPeriodicaFicaOculta() {
        FiltroLog filtro = new FiltroLog();

        assertFalse(filtro.deveMostrar(LISTOU, 0));
        assertFalse(filtro.deveMostrar(LISTOU, 10_000));
        assertEquals(2, filtro.ocultas());
    }

    @Test
    void reservasErrosEAvisosAparecem() {
        FiltroLog filtro = new FiltroLog();

        assertTrue(filtro.deveMostrar("[50051] RESERVADO A1 para cliente-3", 0));
        assertTrue(filtro.deveMostrar("[50052] OCUPADO A1", 0));
        assertTrue(filtro.deveMostrar("Servidor localhost:50052 demorou mais de 2 s (DEADLINE_EXCEEDED)", 0));
        assertTrue(filtro.deveMostrar("[50051] AVISO: Serviço de Nomes indisponível (UNAVAILABLE)", 0));
        assertTrue(filtro.deveMostrar("Erro: java.lang.IllegalStateException: x", 0));
        assertEquals(0, filtro.ocultas());
    }

    @Test
    void puladoRepetidoAparecePrimeiroEDepoisSoForaDaJanela() {
        FiltroLog filtro = new FiltroLog();

        assertTrue(filtro.deveMostrar(PULADO, 1_000));
        assertFalse(filtro.deveMostrar(PULADO, 4_000));
        assertTrue(filtro.deveMostrar(PULADO, 1_000 + FiltroLog.JANELA_REPETICAO_MS));
        assertTrue(filtro.deveMostrar("[CLIENTE] servidor localhost:50051 pulado: UNAVAILABLE", 4_000));
    }

    @Test
    void mostrarTudoDesligaOFiltro() {
        FiltroLog filtro = new FiltroLog();
        filtro.mostrarTudo(true);

        assertTrue(filtro.deveMostrar(LISTOU, 0));
        assertTrue(filtro.deveMostrar(PULADO, 0));
        assertTrue(filtro.deveMostrar(PULADO, 1));
    }
}
