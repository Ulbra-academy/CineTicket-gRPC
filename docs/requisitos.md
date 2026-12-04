# Requisitos: CineTicket gRPC

Situação em 04/12/2026. Fonte: enunciado `Aula13_Trabalho gRPC client-side load balancing.docx`.

**Escopo:** tudo o que o enunciado pede, incluindo as partes extras (bônus Redis e balanceamento automático do gRPC).
**Prazos:** 27/11 apresentação parcial · 04/12 demonstração completa e entrega no GitHub · 11/12 prova individual sobre o código.

## 1. Princípios do código (o código vai ser apresentado)

| # | Princípio |
|---|---|
| P1 | Sintaxe simples: Java "clássico" (classes, `for`, `if`, `try/catch`). Sem streams encadeados, lambdas complexas, genéricos próprios, reflexão ou frameworks (Spring etc.) |
| P2 | Uma classe = uma responsabilidade, com nome que diz o papel (`NameServiceServer`, `LoadBalancer`, `SeatRepository`...) |
| P3 | Classes curtas (meta: até ~150 linhas) e métodos curtos, com nomes em português quando forem do negócio (`reservarAssento`, `proximoServidorSaudavel`) |
| P4 | Regiões críticas pequenas e explícitas, com comentário curto explicando **por que** estão protegidas |
| P5 | Logs legíveis que mostram qual instância atendeu cada requisição (ex.: `[50051] RESERVADO A1 para cliente-3`) |
| P6 | Sem portas de servidores fixas no código do cliente: só o endereço do Serviço de Nomes (argumento, padrão `localhost:50050`) |
| P7 | Poucas dependências: `grpc-netty-shaded`, `grpc-protobuf`, `grpc-stub`, `grpc-services` (health) e `jedis` (bônus) |

## 2. Requisitos funcionais

### Serviço de Nomes (`NameServiceServer`, porta 50050)
| # | Requisito |
|---|---|
| RF01 | `RegisterServer(host, port)`: cada instância se registra ao subir; log "instância X registrada" |
| RF02 | `GetServers()`: devolve a lista de instâncias registradas |
| RF03 | Lista protegida contra acesso concorrente (`synchronized`) |
| RF04 | `UnregisterServer` chamado quando a instância é encerrada normalmente (shutdown hook) |

### Servidor de cinema (`CinemaServer`, N instâncias)
| # | Requisito |
|---|---|
| RF05 | Sobe em qualquer porta passada por argumento (ex.: 50051, 50052, 50053) |
| RF06 | `CinemaService` definido em `.proto`: `ReservarAssento`, `ListarAssentos`; toda resposta diz qual instância atendeu |
| RF07 | Recurso compartilhado entre threads: mapa de assentos da sessão + contador de reservas; acesso com `synchronized` (sem reserva duplicada nem perdida) |
| RF08 | Registra `grpc.health.v1.Health` com `HealthStatusManager` |
| RF09 | Comandos no console do servidor: `off` (NOT_SERVING), `on` (SERVING), `lento` / `normal` (liga/desliga atraso com `Thread.sleep` maior que o deadline), `sair` |
| RF10 | Modo de estado: **local** (padrão, memória da instância) ou **global** (`--redis`, estado no Redis) |

### Cliente (`CinemaClient`, console)
| # | Requisito |
|---|---|
| RF11 | Busca a lista no Serviço de Nomes e mostra na tela |
| RF12 | Cria um `ManagedChannel` + stubs por servidor **uma única vez** e reutiliza |
| RF13 | `LoadBalancer` round-robin próprio: só o avanço do índice é `synchronized`; `Health.Check` fica fora do lock |
| RF14 | Antes de cada requisição chama `Health.Check` com deadline de 2 s; NOT_SERVING, erro ou deadline → pula para o próximo |
| RF15 | Toda chamada de negócio com deadline (2–5 s); trata `DEADLINE_EXCEEDED` e `UNAVAILABLE` com mensagem clara e continua funcionando |
| RF16 | Nenhum servidor saudável → mensagem ao usuário, sem travar o cliente |
| RF17 | Menu: listar servidores, atualizar lista, reservar assento, ver assentos, enviar N requisições em sequência, teste de concorrência (N threads simultâneas) |

## 3. Extras

| # | Requisito |
|---|---|
| EX1 | **Bônus +1,0 pt:** estado compartilhado entre instâncias via Redis (`SET assento:<sessao>:<id> <cliente> NX`), com explicação de por que `synchronized` não basta entre processos. Redis rodando em Docker |
| EX2 | **Desafio extra:** cliente alternativo com balanceamento e health check automáticos do gRPC (`round_robin` + `healthCheckConfig`), em classe separada, **sem substituir** o manual |
| EX3 | **Interface e ambiente de teste:** interface Swing (`cineticket.ui`) que sobe e controla o cluster como processos filhos (nomes 50050, servidores 50051/50052, adicionar, `off`/`on`/`lento`/`normal`/`sair`/derrubar, modo Local/Redis), mostra a grade de assentos pelo round-robin ou pela visão de cada servidor e dispara o teste de concorrência com veredito de venda dupla (`VerificadorDeVendas`). Sem dependência nova; chamadas gRPC em `SwingWorker` |

## 4. Demonstrações (04/12), com o requisito que cobre cada uma

| # | Demonstração | Cobre |
|---|---|---|
| D1 | Subir Serviço de Nomes + 2 instâncias e mostrar o registro | RF01, RF05 |
| D2 | Cliente mostra a lista obtida do Serviço de Nomes | RF11, P6 |
| D3 | 6 requisições seguidas alternando entre as instâncias | RF13 |
| D4 | `off` numa instância → cliente pula; `on` → volta ao rodízio | RF09, RF14 |
| D5 | Encerrar uma instância → cliente segue com as restantes | RF15 |
| D6 | Todas fora → mensagem "nenhum servidor saudável" | RF16 |
| D7 | `lento` → `DEADLINE_EXCEEDED` tratado | RF09, RF15 |
| D8 | Muitas threads disputando o mesmo assento → só uma reserva; contador sem perda | RF07, RF17 |
| D9 | Modo local: o mesmo assento reservado uma vez em cada instância (estado independente) | RF10 |
| D10 | Modo `--redis`: o mesmo assento só é reservado uma vez no cluster | EX1 |
| D11 | Cliente automático do gRPC balanceando sozinho | EX2 |
| D12 | Mesmo disparo concorrente em A1 nos dois modos: no local, venda dupla **detectada** (A1 vendido 1x por instância); no `--redis`, ausente (1 venda no cluster). Pela interface ou pela opção `6` do cliente. Executada em 04/12 (Linux): interface pelo `InterfaceIntegracaoTest`, console pelo `demo-linux.sh` | RF10, EX1, EX3 |

## 5. Ambiente e entrega

- Java 21 (JDK em `%USERPROFILE%\tools\jdk-21.0.12.1+1`, fora do PATH); Maven via **Maven Wrapper** (`mvnw`), sem instalar Maven.
- Redis via Docker (`docker run -d --name cineticket-redis -p 6379:6379 redis:7`; nas vezes seguintes, `docker start cineticket-redis`), para EX1 e D12.
- Scripts simples para subir cada componente (`.bat`/`.sh`), usados na demonstração.
- Entrega: repositório no GitHub até 04/12 com código, `.proto` e README com instruções de execução.
