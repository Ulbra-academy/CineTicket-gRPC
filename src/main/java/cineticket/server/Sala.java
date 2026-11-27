package cineticket.server;

import java.util.ArrayList;
import java.util.List;

/** A sala de cinema: fileiras A a E, assentos 1 a 8 (A1 ... E8). */
public class Sala {

    public static final String[] FILEIRAS = {"A", "B", "C", "D", "E"};
    public static final int ASSENTOS_POR_FILEIRA = 8;

    /** Lista todos os assentos da sala, em ordem: A1, A2, ..., E8. */
    public static List<String> todosOsAssentos() {
        List<String> assentos = new ArrayList<>();
        for (String fileira : FILEIRAS) {
            for (int numero = 1; numero <= ASSENTOS_POR_FILEIRA; numero++) {
                assentos.add(fileira + numero);
            }
        }
        return assentos;
    }

    /** true se o assento existe na sala. */
    public static boolean existe(String assento) {
        return todosOsAssentos().contains(assento);
    }
}
