# CineTicket gRPC

Sistema distribuído de reserva de assentos de cinema, feito em **Java + gRPC**, para a disciplina de **Sistemas Paralelos e Distribuídos**.

![Arquitetura](arquitetura.jpg)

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

## Como executar

Ver `README.md` (scripts em `scripts/`).

## Autor

Danilo Fernandes

---

# Arquitetura (detalhada)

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

---

# Protocolo: contratos gRPC (versão final em `src/main/proto/`)

## `nameservice.proto`
```proto
syntax = "proto3";
package cineticket;

service NameService {
  rpc RegisterServer   (ServerInfo) returns (RegisterReply);
  rpc UnregisterServer (ServerInfo) returns (RegisterReply);
  rpc GetServers       (Empty)      returns (ServerList);
}

message Empty {}
message RegisterRequest { string host = 1; int32 port = 2; }
message RegisterReply   { bool ok = 1; }
message ServerList      { repeated ServerInfo servers = 1; }
message ServerInfo      { string host = 1; int32 port = 2; }
```

## `cinema.proto`
```proto
service CinemaService {
  rpc ReservarAssento (ReservaRequest) returns (ReservaReply);
  rpc ListarAssentos  (SessaoRequest)  returns (AssentosReply);
}

message ReservaRequest { string sessao = 1; string assento = 2; string cliente = 3; }
message ReservaReply   { bool sucesso = 1; string mensagem = 2; string servidor = 3; }
message SessaoRequest  { string sessao = 1; }
message AssentosReply  { map<string, string> assentos = 1; } // id -> LIVRE | RESERVADO
```

## Health
Usa o serviço padrão `grpc.health.v1.Health` (`Check`), com `SERVING` e `NOT_SERVING`.

---

# Plano de desenvolvimento

Situação em 27/11/2026. Pendências detalhadas em `docs/status.md`.

- [x] 1. Projeto Maven (Maven Wrapper) com dependências gRPC e plugin protobuf
- [x] 2. Arquivos `.proto` (`nameservice`, `cinema`)
- [x] 3. `NameServiceServer` (porta 50050), com `UnregisterServer`
- [x] 4. `CinemaServer` com `CinemaService` e `synchronized`
- [x] 5. Health service em cada instância + comandos de console (`off`/`on`/`lento`/`normal`/`sair`)
- [x] 6. Registro automático no Serviço de Nomes (e remoção ao sair)
- [x] 7. `CinemaClient` com pool de `ManagedChannel`
- [x] 8. Load balancer round-robin + health check (deadline 2 s)
- [x] 9. Testes de concorrência e de falha de instância (52 testes; demonstrações reais em 27/11)
- [ ] 10. (Bônus) Redis (`SET NX`): código e testes prontos, **falta executar** (Docker precisa de WSL2)
- [x] 11. README com instruções de execução
- [x] 12. (Extra) Cliente com balanceamento automático do gRPC (`AutoBalancedClient`)
- [ ] 13. Ajustes finais de código e entrega no GitHub (04/12)
