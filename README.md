# CineTicket gRPC

Sistema distribuído de reserva de assentos de cinema em **Java + gRPC**, trabalho de Sistemas Paralelos e Distribuídos (gRPC client-side load balancing).

![Arquitetura](arquitetura.jpg)

- **Serviço de Nomes** (porta 50050): diz **onde** estão os servidores.
- **Health Check** (`grpc.health.v1.Health`): diz **quais** servidores estão saudáveis.
- **Round-robin no cliente**: decide **para qual** servidor vai cada chamada.
- Cada servidor protege o mapa de assentos com `synchronized`. Com `--redis`, o estado fica compartilhado entre as instâncias (bônus).

Mais detalhes: [`docs/diagramas-explicados.md`](docs/diagramas-explicados.md) (diagramas com explicações), [`docs/modulos.md`](docs/modulos.md) (classes), [`docs/requisitos.md`](docs/requisitos.md) (requisitos e demonstrações).

## Requisitos

- JDK 21. O caminho padrão está em `scripts/ambiente.bat` (`%USERPROFILE%\tools\jdk-21.0.12.1+1`); se `JAVA_HOME` já estiver definido, ele é usado.
- Maven **não** precisa estar instalado: o projeto usa o Maven Wrapper (`mvnw.cmd`).
- Opcional (bônus): Redis em `localhost:6379`, por exemplo `docker run -d --name cineticket-redis -p 6379:6379 redis:7`.

## Como executar (Windows)

Cada componente roda no seu próprio terminal, nesta ordem:

```bat
scripts\compilar.bat                 :: uma vez: compila e prepara o classpath
scripts\1-servico-de-nomes.bat       :: terminal 1: Serviço de Nomes (50050)
scripts\2-servidor.bat 50051         :: terminal 2: instância 1
scripts\2-servidor.bat 50052         :: terminal 3: instância 2
scripts\3-cliente.bat                :: terminal 4: cliente com menu
```

Modo com estado global (bônus): `scripts\2-servidor.bat 50051 --redis localhost:6379` (e o mesmo na 50052).
Extra (balanceamento automático do gRPC): `scripts\4-cliente-automatico.bat 6`.

### Comandos no console do servidor

| Comando | Efeito |
|---|---|
| `off` / `on` | Health passa para `NOT_SERVING` / `SERVING` |
| `lento` / `normal` | Liga/desliga atraso de 3 s por chamada (maior que o deadline de 2 s do cliente) |
| `status` | Mostra saúde e modo lento |
| `sair` | Remove o registro do Serviço de Nomes e encerra |

### Menu do cliente

`1` listar servidores · `2` atualizar lista · `3` reservar assento · `4` ver assentos · `5` enviar N reservas seguidas · `6` teste de concorrência · `0` sair.
A sala tem os assentos A1 a E8.

## Testes

```bat
set JAVA_HOME=%USERPROFILE%\tools\jdk-21.0.12.1+1
mvnw.cmd test
```

52 testes (JUnit 5 + gRPC in-process). Os 4 testes do Redis só rodam se houver Redis em `localhost:6379`; sem ele, são pulados.

## Estrutura

```
src/main/proto/                 nameservice.proto, cinema.proto
src/main/java/cineticket/
  nameservice/                  NameServiceServer, NameServiceImpl, ServerRegistry
  server/                       CinemaServer, CinemaServiceImpl, SeatRepository,
                                LocalSeatRepository, RedisSeatRepository, Sala,
                                NameServiceRegistrar, ServerConsole
  client/                       CinemaClient, LoadBalancer, ServerConnection,
                                NameServiceClient, ConcurrencyTester,
                                AutoBalancedClient, NameServiceResolver(Provider)
src/test/java/cineticket/       testes de cada pacote
scripts/                        .bat da demonstração
docs/                           requisitos, módulos, diagramas, status
```

## Autor

Danilo Fernandes
