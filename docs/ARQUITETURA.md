# Arquitetura

## 1. Serviço de Nomes (porta 50050)
`NameServiceServer` guarda a lista de instâncias ativas em memória.
- `RegisterServer(port)`: chamado por cada servidor ao iniciar.
- `GetServers()`: chamado pelo cliente para obter a lista.
- A lista deve ser thread-safe (`CopyOnWriteArrayList` ou `synchronized`).

## 2. Cliente gRPC (`CinemaClient`)
- **Pool de `ManagedChannel`**: um canal por servidor retornado por `GetServers()`.
- **Load balancer manual**:
  - Índice circular protegido por `synchronized` (round-robin).
  - Health check por `grpc.health.v1.Health/Check` com deadline de 2 s.
  - Filtro de servidores saudáveis: só estados `SERVING` entram na rotação.
  - Se o servidor falhar ou estourar o deadline, é pulado e o próximo é tentado.

## 3. Cluster de servidores (Java gRPC)
Cada instância (50051, 50052, ...) expõe:
- `grpc.health.v1.Health` com `SERVING` / `NOT_SERVING`.
- `CinemaService`, com controle de concorrência: operações sobre o mapa de assentos em bloco `synchronized`, evitando que duas threads reservem o mesmo assento.
- **Memória local**: mapa de assentos (`Map<String, Estado>`).

### Limitação da memória local
Sem a camada opcional, cada instância tem seu próprio mapa. O mesmo assento pode ser reservado uma vez em cada instância. A camada 4 resolve isso.

## 4. Camada opcional: Redis / banco compartilhado (bônus +1,0 pt)
Estado global sincronizado entre as instâncias:
- `SET assento:<sessao>:<id> <cliente> NX` para reserva atômica, ou
- lock distribuído por assento.
- O `synchronized` local continua valendo como primeira barreira.

## Decisões de projeto
| Tema | Decisão |
|------|---------|
| Linguagem | Java 17+ |
| Build | Maven |
| RPC | gRPC (`grpc-java`) + `grpc-services` (health) |
| Balanceamento | Manual, no cliente (sem `round_robin` nativo do gRPC) |
| Concorrência | `synchronized` por instância; Redis para estado global |
