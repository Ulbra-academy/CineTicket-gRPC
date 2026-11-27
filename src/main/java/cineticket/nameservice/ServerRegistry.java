package cineticket.nameservice;

import cineticket.grpc.ServerInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Lista das instâncias de servidor ativas, guardada na memória do Serviço de Nomes.
 * Vários clientes e servidores chamam o Serviço de Nomes ao mesmo tempo (cada chamada
 * roda numa thread do gRPC), por isso todos os métodos são synchronized.
 */
public class ServerRegistry {

    private final List<ServerInfo> servidores = new ArrayList<ServerInfo>();

    /** Registra a instância. Devolve false se ela já estava na lista. */
    // synchronized: "verificar se já existe" e "adicionar" precisam ser um passo só,
    // senão duas threads poderiam adicionar a mesma instância duas vezes.
    public synchronized boolean registrar(ServerInfo servidor) {
        if (servidores.contains(servidor)) {
            return false;
        }
        servidores.add(servidor);
        return true;
    }

    /** Remove a instância. Devolve false se ela não estava na lista. */
    // synchronized: alterar o ArrayList enquanto outra thread lê ou escreve corromperia a lista.
    public synchronized boolean remover(ServerInfo servidor) {
        return servidores.remove(servidor);
    }

    /** Devolve uma cópia da lista, para quem chamou não mexer na lista original. */
    // synchronized: a cópia não pode ser feita no meio de um registrar/remover.
    public synchronized List<ServerInfo> listar() {
        return new ArrayList<ServerInfo>(servidores);
    }
}
