package cineticket.client;

import java.net.URI;

import io.grpc.NameResolver;
import io.grpc.NameResolverProvider;
import io.grpc.NameResolverRegistry;

/**
 * Ensina o gRPC a entender endereços do tipo "nomes://host:porta".
 * O canal pergunta aqui qual resolvedor usar para esse esquema.
 */
public class NameServiceResolverProvider extends NameResolverProvider {

    public static final String ESQUEMA = "nomes";

    /** Registra este provedor no gRPC. Deve ser chamado antes de criar o canal. */
    public static void registrar() {
        NameResolverRegistry.getDefaultRegistry().register(new NameServiceResolverProvider());
    }

    @Override
    public NameResolver newNameResolver(URI alvo, NameResolver.Args args) {
        if (!ESQUEMA.equals(alvo.getScheme())) {
            return null; // não é conosco
        }
        return new NameServiceResolver(alvo.getHost(), alvo.getPort());
    }

    @Override
    public String getDefaultScheme() {
        return ESQUEMA;
    }

    @Override
    protected boolean isAvailable() {
        return true;
    }

    @Override
    protected int priority() {
        return 5; // prioridade normal
    }
}
