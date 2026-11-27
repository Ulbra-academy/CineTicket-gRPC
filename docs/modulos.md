# Módulos de desenvolvimento: CineTicket gRPC

Situação em 27/11/2026. Requisitos em `docs/requisitos.md` (RF = requisito funcional, EX = extra, P = princípio do código).

Um único projeto Maven; cada **módulo é um pacote Java** com seus testes em `src/test/java/<mesmo pacote>`.
Contratos já prontos (não alterar sem combinar): `src/main/proto/*.proto` (classes geradas em `cineticket.grpc`), `cineticket.server.SeatRepository` e `cineticket.server.Sala`.

## Build e testes

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\tools\jdk-21.0.12.1+1"
.\mvnw.cmd -q -B test                          # todos os testes
.\mvnw.cmd -q -B test -Dtest="LoadBalancerTest" # um teste
```
Testes: JUnit 5 + `grpc-inprocess` (`InProcessServerBuilder` / `InProcessChannelBuilder`), sem portas reais.

## Módulo 1: `cineticket.nameservice` (RF01–RF04)

| Classe | Papel |
|---|---|
| `ServerRegistry` | Lista de instâncias ativas. Métodos `synchronized`: `registrar(ServerInfo)` (ignora duplicado), `remover(ServerInfo)`, `listar()` (devolve cópia) |
| `NameServiceImpl` | `NameServiceGrpc.NameServiceImplBase`: `registerServer`, `unregisterServer`, `getServers`; log `[NOMES] instância localhost:50051 registrada` |
| `NameServiceServer` | `main(args)`: porta (padrão 50050), sobe o servidor e fica esperando (`awaitTermination`) |

Testes: `ServerRegistryTest` (registro, duplicado, remoção, várias threads registrando ao mesmo tempo sem perder nenhum), `NameServiceImplTest` (in-process: registrar → listar → remover).

## Módulo 2: `cineticket.server` (RF05–RF10, modo local)

| Classe | Papel |
|---|---|
| `LocalSeatRepository` | `SeatRepository` em memória: `HashMap` de `"sessao:assento" -> cliente` + contador `int`; `reservar`, `listarReservados`, `totalReservas` são `synchronized` |
| `CinemaServiceImpl` | `CinemaServiceGrpc.CinemaServiceImplBase`. Recebe `SeatRepository` e o nome da instância (`"localhost:50051"`). `reservarAssento`: valida com `Sala.existe`, reserva, responde `sucesso/mensagem/servidor/total_reservas`, log `[50051] RESERVADO A1 para cliente-3` ou `[50051] OCUPADO A1`. `listarAssentos`: todos os assentos de `Sala`, `"LIVRE"` ou o cliente. Campo `volatile boolean lento`: quando true, cada chamada faz `Thread.sleep(3000)` antes de responder (demonstração de deadline) |
| `NameServiceRegistrar` | Abre canal para o Serviço de Nomes; `registrar()` e `remover()` com deadline de 2 s; falha vira log, não derruba o servidor |
| `ServerConsole` | Lê comandos do `System.in` numa thread: `off` (NOT_SERVING), `on` (SERVING), `lento`, `normal`, `status`, `sair`. Recebe `HealthStatusManager` e `CinemaServiceImpl`. Lógica de comando num método testável `executar(String comando)` que devolve a mensagem |
| `CinemaServer` | `main(args)`: `<porta> [--nomes host:porta] [--redis host:porta]`. Monta o repositório (local, ou `new RedisSeatRepository(host, porta)` se `--redis`), registra `CinemaServiceImpl` + `HealthStatusManager.getHealthService()` com status SERVING, registra no Serviço de Nomes, shutdown hook que remove o registro, inicia o `ServerConsole` |

Testes: `LocalSeatRepositoryTest` (100 threads no mesmo assento → 1 sucesso; 40 threads em assentos diferentes → contador 40), `CinemaServiceImplTest` (in-process: reservar, ocupado, assento inexistente, listar, modo lento), `ServerConsoleTest` (`off`/`on` mudam o status do `HealthStatusManager`; `lento`/`normal`).

## Módulo 3: `cineticket.client` (RF11–RF17, round-robin manual)

| Classe | Papel |
|---|---|
| `NameServiceClient` | `buscarServidores()`: chama `GetServers` com deadline 2 s, devolve `List<ServerInfo>`; erro → lista vazia + mensagem |
| `ServerConnection` | Um servidor: `ManagedChannel` + `CinemaServiceBlockingStub` + `HealthBlockingStub`, criados **uma vez**; `nome()` = `"host:porta"`; `fechar()`. Construtor alternativo que recebe um `ManagedChannel` pronto (para testes) |
| `LoadBalancer` | `List<ServerConnection>`; `private synchronized int avancarIndice()`; `ServerConnection proximoServidorSaudavel()` com `Health.Check` (deadline 2 s) **fora** do lock; null se nenhum saudável. Log de servidor pulado e motivo (NOT_SERVING, DEADLINE_EXCEEDED, UNAVAILABLE) |
| `CinemaClient` | `main(args)`: `[host:porta do Serviço de Nomes]`, padrão `localhost:50050`. Menu de console: 1 listar servidores, 2 atualizar lista, 3 reservar assento, 4 ver assentos, 5 enviar N reservas seguidas, 6 teste de concorrência, 0 sair. Métodos `reservar(...)` e `listarAssentos(...)`: escolhem servidor pelo `LoadBalancer`, chamam com deadline de 2 s, tratam `DEADLINE_EXCEEDED` / `UNAVAILABLE` e "nenhum servidor saudável" |
| `ConcurrencyTester` | Teste de concorrência: N threads (`ExecutorService`) tentando reservar o **mesmo** assento e/ou assentos diferentes; imprime quantas conseguiram, quantas falharam e qual instância atendeu cada uma |

Testes (com servidores in-process falsos + `HealthStatusManager`): `LoadBalancerTest` (alterna entre 2 servidores; pula NOT_SERVING e volta quando SERVING; null quando todos fora; servidor fechado é pulado), `CinemaClientTest` (reserva identifica a instância; deadline estourado é tratado sem exceção; nenhum saudável gera mensagem), `ConcurrencyTesterTest`.

## Módulo 4: extras (EX1, EX2)

| Classe | Papel |
|---|---|
| `cineticket.server.RedisSeatRepository` | `SeatRepository` com Jedis (`JedisPooled`): `reservar` = `SET assento:<sessao>:<assento> <cliente> NX` (atômico entre instâncias) + `INCR reservas:total`; `listarReservados` = `KEYS`/`SCAN` do prefixo da sessão; `totalReservas` = `GET reservas:total`. Comentário explicando por que `synchronized` não basta entre processos |
| `cineticket.client.NameServiceResolverProvider` + `NameServiceResolver` | `NameResolver` do gRPC para o esquema `nomes://host:porta`: consulta `GetServers` e entrega os endereços ao canal |
| `cineticket.client.AutoBalancedClient` | `main(args)`: um só `ManagedChannel` para `nomes://localhost:50050` com service config `{"loadBalancingConfig":[{"round_robin":{}}],"healthCheckConfig":{"serviceName":""}}`; envia N reservas e mostra qual instância atendeu. Não substitui o cliente manual |

Testes: `RedisSeatRepositoryTest` (só roda se houver Redis em `localhost:6379`: `Assumptions`; dois repositórios = duas instâncias → mesmo assento reservado uma vez só; concorrência), `AutoBalancedClientTest` (in-process ou portas locais: distribui entre 2 servidores).
