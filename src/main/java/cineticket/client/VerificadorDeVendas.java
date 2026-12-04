package cineticket.client;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Confere os resultados de um teste de concorrência e diz quantas vezes cada
 * assento foi VENDIDO (reserva com sucesso). Erros e recusas não contam como venda.
 * Venda dupla = o mesmo assento vendido mais de uma vez.
 */
public class VerificadorDeVendas {

    private final Map<String, Integer> vendas = new TreeMap<String, Integer>();
    private final Map<String, Set<String>> servidoresDaVenda = new TreeMap<String, Set<String>>();

    public VerificadorDeVendas(List<ResultadoReserva> resultados) {
        for (ResultadoReserva resultado : resultados) {
            if (!resultado.sucesso()) {
                continue;
            }
            Integer atual = vendas.get(resultado.assento());
            vendas.put(resultado.assento(), atual == null ? 1 : atual + 1);
            Set<String> servidores = servidoresDaVenda.get(resultado.assento());
            if (servidores == null) {
                servidores = new LinkedHashSet<String>();
                servidoresDaVenda.put(resultado.assento(), servidores);
            }
            servidores.add(resultado.servidor());
        }
    }

    public int vendasDe(String assento) {
        Integer total = vendas.get(assento);
        return total == null ? 0 : total;
    }

    /** Assentos vendidos mais de uma vez, em ordem alfabética. */
    public List<String> assentosVendidosMaisDeUmaVez() {
        List<String> duplicados = new ArrayList<String>();
        for (Map.Entry<String, Integer> venda : vendas.entrySet()) {
            if (venda.getValue() > 1) {
                duplicados.add(venda.getKey());
            }
        }
        return duplicados;
    }

    public boolean houveVendaDupla() {
        return !assentosVendidosMaisDeUmaVez().isEmpty();
    }

    /** Uma linha por assento vendido: "OK: A1 vendido 1 vez" ou "VENDA DUPLA: A1 vendido 2x (...)". */
    public String veredito() {
        if (vendas.isEmpty()) {
            return "Nenhuma venda registrada";
        }
        StringBuilder texto = new StringBuilder();
        for (Map.Entry<String, Integer> venda : vendas.entrySet()) {
            String assento = venda.getKey();
            int quantidade = venda.getValue();
            if (texto.length() > 0) {
                texto.append('\n');
            }
            if (quantidade == 1) {
                texto.append("OK: ").append(assento).append(" vendido 1 vez");
            } else {
                texto.append("VENDA DUPLA: ").append(assento).append(" vendido ")
                        .append(quantidade).append("x (")
                        .append(String.join(", ", servidoresDaVenda.get(assento))).append(")");
            }
        }
        return texto.toString();
    }
}
