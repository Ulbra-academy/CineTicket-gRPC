# Diagramas: CineTicket gRPC

Situação em 04/12/2026. Diagramas em Mermaid: o GitHub desenha direto; para ver no navegador, abra `docs/diagramas.html`.

## 1. Arquitetura (componentes e portas)

```mermaid
flowchart LR
    subgraph CLI["Cliente gRPC — CinemaClient"]
        NSC["NameServiceClient<br/>(descobre servidores)"]
        LB["LoadBalancer<br/>round-robin + Health.Check<br/>(deadline 2 s)"]
        SC1["ServerConnection<br/>localhost:50051"]
        SC2["ServerConnection<br/>localhost:50052"]
        NSC --> LB
        LB --> SC1
        LB --> SC2
    end

    NS["Serviço de Nomes<br/>NameServiceServer :50050<br/>ServerRegistry (synchronized)"]

    subgraph CLUSTER["Cluster de servidores"]
        subgraph I1["CinemaServer :50051"]
            H1["Health<br/>SERVING / NOT_SERVING"]
            C1["CinemaServiceImpl"]
            R1[("LocalSeatRepository<br/>synchronized")]
            C1 --> R1
        end
        subgraph I2["CinemaServer :50052"]
            H2["Health<br/>SERVING / NOT_SERVING"]
            C2["CinemaServiceImpl"]
            R2[("LocalSeatRepository<br/>synchronized")]
            C2 --> R2
        end
    end

    REDIS[("Redis :6379<br/>SET NX — bônus")]

    I1 -- "1. RegisterServer" --> NS
    I2 -- "1. RegisterServer" --> NS
    NSC -- "2. GetServers" --> NS
    SC1 -- "3. Health.Check / 4. ReservarAssento" --> I1
    SC2 -- "3. Health.Check / 4. ReservarAssento" --> I2
    C1 -. "--redis (opcional)" .-> REDIS
    C2 -. "--redis (opcional)" .-> REDIS
```

## 2. Inicialização: registro e descoberta

```mermaid
sequenceDiagram
    autonumber
    participant S1 as CinemaServer :50051
    participant S2 as CinemaServer :50052
    participant NS as Serviço de Nomes :50050
    participant C as CinemaClient

    S1->>NS: RegisterServer(localhost, 50051)
    NS-->>S1: ok
    S2->>NS: RegisterServer(localhost, 50052)
    NS-->>S2: ok
    C->>NS: GetServers() [deadline 2 s]
    NS-->>C: [localhost:50051, localhost:50052]
    Note over C: cria 1 ManagedChannel + stubs por servidor<br/>(uma única vez, reutilizados)
```

## 3. Uma reserva: round-robin + health check + deadline

```mermaid
sequenceDiagram
    autonumber
    participant C as CinemaClient
    participant LB as LoadBalancer
    participant S as Servidor escolhido

    C->>LB: proximoServidorSaudavel()
    LB->>LB: avancarIndice() — synchronized (só o índice)
    LB->>S: Health.Check [deadline 2 s] — fora do lock
    alt SERVING
        S-->>LB: SERVING
        LB-->>C: servidor
        C->>S: ReservarAssento(sessao, A1, cliente) [deadline 2 s]
        S->>S: repositorio.reservar() — synchronized
        S-->>C: sucesso + "localhost:5005x" + total
    else NOT_SERVING, erro ou deadline
        S-->>LB: falha
        LB->>LB: tenta o próximo da lista
    else nenhum saudável
        LB-->>C: null
        C->>C: "Nenhum servidor saudável disponível"
    end
```

## 4. Lógica do `LoadBalancer.proximoServidorSaudavel()`

```mermaid
flowchart TD
    A([início]) --> B{"tentou todos<br/>os servidores?"}
    B -- sim --> Z(["devolve null<br/>→ nenhum saudável"])
    B -- não --> C["i = avancarIndice()<br/><b>synchronized</b>: índice = (índice+1) % n"]
    C --> D["Health.Check(servidor i)<br/>deadline 2 s — <b>fora do lock</b>"]
    D --> E{resposta}
    E -- SERVING --> F([devolve servidor i])
    E -- "NOT_SERVING" --> G["log: pulado (NOT_SERVING)"]
    E -- "DEADLINE_EXCEEDED /<br/>UNAVAILABLE" --> G2["log: pulado (motivo)"]
    G --> B
    G2 --> B
```

## 5. Concorrência: estado local × estado global

```mermaid
flowchart TB
    subgraph LOCAL["Modo local (padrão)"]
        direction LR
        T1["thread 1"] & T2["thread 2"] & T3["thread N"] --> SY["synchronized<br/>reservar()"]
        SY --> M1[("HashMap da<br/>instância 50051")]
        TB["threads da<br/>instância 50052"] --> SY2["synchronized"] --> M2[("HashMap da<br/>instância 50052")]
        NOTE1["Dentro da instância: só 1 thread reserva A1.<br/>Entre instâncias: A1 pode ser reservado 1 vez EM CADA<br/>(cada processo tem sua própria memória)."]
    end
    subgraph GLOBAL["Modo --redis (bônus)"]
        direction LR
        X1["instância 50051"] --> RS[("Redis<br/>SET assento:sessao:A1 cliente NX")]
        X2["instância 50052"] --> RS
        NOTE2["SET NX é atômico no Redis:<br/>só o primeiro grava; A1 é reservado<br/>1 vez no cluster inteiro."]
    end
```

## 6. Tratamento de falhas (demonstrações D4–D7)

```mermaid
stateDiagram-v2
    [*] --> SERVING: servidor sobe e se registra
    SERVING --> NOT_SERVING: comando "off"
    NOT_SERVING --> SERVING: comando "on"
    SERVING --> Lento: comando "lento" (sleep 3 s)
    Lento --> SERVING: comando "normal"
    SERVING --> Fora: "sair" (remove do Serviço de Nomes) ou queda
    NOT_SERVING --> Fora
    Fora --> [*]

    note right of NOT_SERVING: cliente pula (Health.Check)
    note right of Lento: cliente recebe DEADLINE_EXCEEDED e segue
    note right of Fora: cliente recebe UNAVAILABLE e pula
```

## 7. Classes por pacote

```mermaid
classDiagram
    direction LR
    namespace nameservice {
        class NameServiceServer {
            +main(args)
        }
        class NameServiceImpl {
            +registerServer()
            +unregisterServer()
            +getServers()
        }
        class ServerRegistry {
            +registrar() synchronized
            +remover() synchronized
            +listar() synchronized
        }
    }
    namespace server {
        class CinemaServer {
            +main(args)
            +iniciar()
            +encerrar()
        }
        class CinemaServiceImpl {
            +reservarAssento()
            +listarAssentos()
            +setLento()
        }
        class SeatRepository {
            <<interface>>
            +reservar()
            +listarReservados()
            +totalReservas()
        }
        class LocalSeatRepository {
            synchronized
        }
        class RedisSeatRepository {
            SET NX
        }
        class NameServiceRegistrar {
            +registrar()
            +remover()
        }
        class ServerConsole {
            +executar(comando)
        }
        class Sala {
            +todosOsAssentos()
            +existe()
        }
    }
    namespace client {
        class CinemaClient {
            +main(args)
            +reservar()
            +listarAssentos()
        }
        class LoadBalancer {
            -avancarIndice() synchronized
            +proximoServidorSaudavel()
        }
        class ServerConnection {
            +nome()
            +cinema()
            +saude()
        }
        class NameServiceClient {
            +buscarServidores()
        }
        class ConcurrencyTester {
            +testarMesmoAssento()
            +testarAssentosDiferentes()
        }
        class AutoBalancedClient {
            +main(args) extra
        }
        class NameServiceResolver {
            extra
        }
        class ClientMenu {
            +executar()
        }
        class ResultadoReserva {
            <<record>>
        }
        class VerificadorDeVendas {
            +veredito()
            +houveVendaDupla()
        }
        class NameServiceResolverProvider {
            extra
        }
    }
    namespace ui {
        class CineTicketApp {
            +main(args)
            +criarJanela()
        }
        class GerenciadorCluster {
            +iniciarPadrao()
            +adicionarServidor()
            +derrubar()
            +alternarModo()
            +encerrarTudo()
        }
        class ProcessoServidor {
            +iniciar()
            +enviar(comando)
            +derrubar()
        }
        class PainelCluster
        class PainelAssentos
        class PainelConcorrencia
        class PainelLog
        class FiltroLog
        class Tema
        class Apoio
    }
    NameServiceServer --> NameServiceImpl
    NameServiceImpl --> ServerRegistry
    CinemaServer --> CinemaServiceImpl
    CinemaServer --> NameServiceRegistrar
    CinemaServer --> ServerConsole
    CinemaServiceImpl --> SeatRepository
    CinemaServiceImpl --> Sala
    SeatRepository <|.. LocalSeatRepository
    SeatRepository <|.. RedisSeatRepository
    CinemaClient --> LoadBalancer
    CinemaClient --> NameServiceClient
    CinemaClient --> ConcurrencyTester
    LoadBalancer --> ServerConnection
    AutoBalancedClient --> NameServiceResolver
    CinemaClient --> ClientMenu
    ConcurrencyTester --> ResultadoReserva
    VerificadorDeVendas --> ResultadoReserva
    NameServiceResolverProvider --> NameServiceResolver
    CineTicketApp --> GerenciadorCluster
    CineTicketApp --> PainelCluster
    CineTicketApp --> PainelAssentos
    CineTicketApp --> PainelConcorrencia
    CineTicketApp --> PainelLog
    GerenciadorCluster --> ProcessoServidor
    GerenciadorCluster --> LoadBalancer
    PainelConcorrencia --> ConcurrencyTester
    PainelConcorrencia --> VerificadorDeVendas
    PainelLog --> FiltroLog
```

## 8. Zona crítica no cluster: estado central com `SET NX` atômico

```mermaid
flowchart LR
    CLI["Cliente gRPC<br/>round-robin + Health.Check"]

    subgraph CLUSTER["Cluster de servidores"]
        A["Servidor A<br/>localhost:50051"]
        B["Servidor B<br/>localhost:50052"]
    end

    subgraph CENTRAL["Estado central — Redis :6379 (modo --redis)"]
        LUA["Script Lua (uma operação só):<br/>SET assento:sessao:A1 cliente NX<br/>se gravou: INCR reservas:total"]
        K[("assento:sessao:A1 = cliente-7<br/>reservas:total")]
        LUA --> K
    end

    CLI -- "ReservarAssento A1" --> A
    CLI -- "ReservarAssento A1" --> B
    A -- "zona crítica" --> LUA
    B -- "zona crítica" --> LUA
    A -. "modo local: HashMap próprio<br/>(synchronized só nesta JVM)" .-> LA[("memória do A")]
    B -. "modo local: HashMap próprio<br/>(synchronized só nesta JVM)" .-> LB[("memória do B")]
```

## 9. Interface gráfica: quem sobe e controla o cluster

```mermaid
flowchart LR
    subgraph UI["CineTicketApp (Swing, tema escuro)"]
        PC["PainelCluster<br/>off · on · lento · normal · sair<br/>Derrubar · Reiniciar · Adicionar"]
        PA["PainelAssentos<br/>grade A1..E8"]
        PCO["PainelConcorrencia<br/>Disparar · Limpar resultados"]
        PL["PainelLog<br/>FiltroLog"]
        GC["GerenciadorCluster<br/>dono dos processos"]
        PC --> GC
        PA --> GC
        PCO --> GC
    end

    subgraph PROC["Processos filhos (ProcessoServidor)"]
        N["NameServiceServer :50050"]
        S1["CinemaServer :50051"]
        S2["CinemaServer :50052"]
    end

    REDIS[("Redis :6379<br/>modo --redis")]

    GC -- "inicia / derruba / stdin: comandos do ServerConsole" --> N
    GC -- "inicia / derruba / stdin" --> S1
    GC -- "inicia / derruba / stdin" --> S2
    GC -- "LoadBalancer + ServerConnection (gRPC)" --> S1
    GC -- "LoadBalancer + ServerConnection (gRPC)" --> S2
    S1 -.-> REDIS
    S2 -.-> REDIS
    N -. "stdout dos filhos" .-> PL
```
