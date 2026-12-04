package cineticket.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

class VerificadorDeVendasTest {

    private static ResultadoReserva venda(String assento, String servidor) {
        return new ResultadoReserva("cliente", assento, servidor, true, "OK", "RESERVADO " + assento, 1, 5);
    }

    private static ResultadoReserva recusa(String assento, String servidor) {
        return new ResultadoReserva("cliente", assento, servidor, false, "OK", "OCUPADO " + assento, 1, 5);
    }

    private static ResultadoReserva erro(String assento, String servidor) {
        return new ResultadoReserva("cliente", assento, servidor, false, "UNAVAILABLE",
                "Servidor " + servidor + " fora do ar (UNAVAILABLE)", -1, 3);
    }

    @Test
    void umaVendaPorAssentoNaoEDuplicidade() {
        VerificadorDeVendas verificador = new VerificadorDeVendas(
                List.of(venda("A1", "50051"), venda("A2", "50052")));
        assertEquals(1, verificador.vendasDe("A1"));
        assertEquals(1, verificador.vendasDe("A2"));
        assertFalse(verificador.houveVendaDupla());
        assertTrue(verificador.assentosVendidosMaisDeUmaVez().isEmpty());
    }

    @Test
    void mesmoAssentoVendidoDuasVezesEDetectado() {
        VerificadorDeVendas verificador = new VerificadorDeVendas(
                List.of(venda("A1", "50051"), recusa("A1", "50051"), venda("A1", "50052")));
        assertEquals(2, verificador.vendasDe("A1"));
        assertTrue(verificador.houveVendaDupla());
        assertEquals(List.of("A1"), verificador.assentosVendidosMaisDeUmaVez());
        assertTrue(verificador.veredito().contains("VENDA DUPLA: A1 vendido 2x"));
    }

    @Test
    void recusasEErrosNaoContamComoVenda() {
        VerificadorDeVendas verificador = new VerificadorDeVendas(
                List.of(venda("A1", "50051"), recusa("A1", "50052"), erro("A1", "50052")));
        assertEquals(1, verificador.vendasDe("A1"));
        assertFalse(verificador.houveVendaDupla());
    }

    @Test
    void vereditoDeVendaUnicaEOk() {
        VerificadorDeVendas verificador = new VerificadorDeVendas(List.of(venda("A1", "50051")));
        assertTrue(verificador.veredito().contains("OK: A1 vendido 1 vez"));
    }

    @Test
    void semVendasVereditoDiz() {
        VerificadorDeVendas verificador = new VerificadorDeVendas(List.of(erro("A1", "50051")));
        assertFalse(verificador.houveVendaDupla());
        assertTrue(verificador.veredito().contains("Nenhuma venda registrada"));
    }
}
