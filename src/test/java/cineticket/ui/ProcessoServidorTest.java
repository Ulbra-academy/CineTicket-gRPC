package cineticket.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProcessoServidorTest {

    @Test
    void comandoTemMemoriaClasspathClasseEArgumentos() {
        List<String> comando = ProcessoServidor.montarComando("target/classes",
                ProcessoServidor.CLASSE_SERVIDOR, List.of("50051"));

        assertTrue(comando.get(0).endsWith("java"));
        assertEquals(List.of("-Xmx64m", "-Dstdout.encoding=UTF-8", "-cp", "target/classes",
                ProcessoServidor.CLASSE_SERVIDOR, "50051"), comando.subList(1, comando.size()));
    }

    @Test
    void servidorEmModoRedisRecebeOpcaoRedis() {
        List<String> comando = ProcessoServidor.servidor(50052, "localhost:6379", "cp").comando();

        assertEquals(List.of("50052", "--redis", "localhost:6379"),
                comando.subList(comando.size() - 3, comando.size()));
    }

    @Test
    void servidorEmModoLocalNaoRecebeRedis() {
        List<String> comando = ProcessoServidor.servidor(50051, null, "cp").comando();

        assertFalse(comando.contains("--redis"));
        assertEquals("50051", comando.get(comando.size() - 1));
    }

    @Test
    void rotuloNaoSeRepeteQuandoOServidorJaPrefixa() {
        assertEquals("[50051] RESERVADO A1 para x", ProcessoServidor.rotular("50051", "[50051] RESERVADO A1 para x"));
        assertEquals("[NOMES] instância registrada", ProcessoServidor.rotular("nomes", "[NOMES] instância registrada"));
        assertEquals("[50051] Comandos: off | on", ProcessoServidor.rotular("50051", "Comandos: off | on"));
    }

    @Test
    void servicoDeNomesSobeNaPorta50050() {
        List<String> comando = ProcessoServidor.nomes("cp").comando();

        assertTrue(comando.contains(ProcessoServidor.CLASSE_NOMES));
        assertEquals("50050", comando.get(comando.size() - 1));
    }
}
