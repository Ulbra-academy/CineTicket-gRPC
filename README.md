# CineTicket gRPC

Sistema distribuído de reserva de assentos de cinema, feito em **Java + gRPC**, para a disciplina de **Sistemas Paralelos e Distribuídos**.

![Arquitetura](docs/img/arquitetura.jpg)

## Visão geral

Várias instâncias de um servidor de cinema se registram em um **Serviço de Nomes**. O **cliente** descobre as instâncias, verifica quais estão saudáveis (health check) e distribui as reservas entre elas com um **load balancer manual (round-robin)**. Cada servidor controla a concorrência dos assentos com `synchronized`. Opcionalmente, um **Redis** compartilhado mantém o estado global entre as instâncias (bônus de +1,0 pt).

## Componentes

| # | Componente | Porta | Responsabilidade |
|---|------------|-------|------------------|
| 1 | `NameServiceServer` | 50050 | Mantém a lista de instâncias ativas (`RegisterServer`, `GetServers`) |
| 2 | `CinemaClient` | - | Descobre servidores, faz health check e balanceia a carga |
| 3 | `CinemaServer` (instância 1) | 50051 | `CinemaService` + `grpc.health.v1.Health` |
| 3 | `CinemaServer` (instância 2) | 50052 | `CinemaService` + `grpc.health.v1.Health` |
| 4 | Redis (opcional) | 6379 | Estado global (`SET NX` / lock distribuído) |

## Fluxo

1. Cada servidor chama `RegisterServer(:port)` no Serviço de Nomes ao subir.
2. O cliente chama `GetServers()` e monta um pool de `ManagedChannel`s (50051, 50052).
3. Antes de usar um servidor, o cliente faz `Health.Check()` com **deadline de 2 s** e filtra os que estão `SERVING`.
4. O cliente chama `ReservarAssento()` escolhendo o próximo servidor saudável em **round-robin**.

## Estrutura planejada

```
CineTicket-gRPC/
├── pom.xml
├── docs/                  # documentação e imagens
└── src/main/
    ├── proto/             # contratos .proto
    └── java/cineticket/
        ├── nameservice/   # NameServiceServer
        ├── server/        # CinemaServer, CinemaServiceImpl, SeatRepository
        └── client/        # CinemaClient, LoadBalancer
```

## Documentação

- [Arquitetura](docs/ARQUITETURA.md)
- [Contratos gRPC (protocolo)](docs/PROTOCOLO.md)
- [Plano de desenvolvimento](docs/PLANO.md)

## Como executar

_A preencher quando a implementação estiver pronta._

## Autor

Danilo Fernandes
