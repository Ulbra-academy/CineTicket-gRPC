# Diagramas explicados: CineTicket gRPC

Situação em 04/12/2026. Cada diagrama vem com o que ele mostra, como ler, o que falar na apresentação e onde está no código. Os diagramas sem explicação ficam em `docs/diagramas.md`; versão para o navegador: `docs/diagramas-explicados.html`.

**Sequência sugerida na apresentação:** 1 (visão geral) → 2 (subida) → 3 e 4 (reserva e balanceamento) → 5 (concorrência) → 6 (falhas) → 7 (código) → 8 (zona crítica no cluster, junto com a demonstração D12).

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

**O que mostra:** as três peças do sistema e como elas conversam: o **cliente**, o **Serviço de Nomes** e o **cluster de servidores** (duas instâncias do mesmo programa, em portas diferentes). Embaixo aparece o **Redis**, que é opcional (bônus).

**Como ler:**
- As setas numeradas seguem a ordem do enunciado: **1.** cada servidor se registra (`RegisterServer`); **2.** o cliente pede a lista (`GetServers`); **3.** antes de cada chamada, o cliente consulta a saúde (`Health.Check`); **4.** só então envia a reserva (`ReservarAssento`).
- Dentro do cliente, o `NameServiceClient` descobre os servidores, o `LoadBalancer` escolhe um, e cada `ServerConnection` guarda o canal gRPC de um servidor.
- Dentro de cada instância, o serviço de saúde (`Health`) e o serviço de negócio (`CinemaServiceImpl`) rodam lado a lado; os assentos ficam no `LocalSeatRepository`, protegido por `synchronized`.
- A linha tracejada até o Redis indica o modo `--redis`, em que as instâncias deixam de usar a memória local.

**Para a apresentação:** cada componente tem uma pergunta só. O **Serviço de Nomes** diz **onde** estão os servidores, o **Health Check** diz **quais** estão saudáveis, e o **round-robin** decide **para qual** vai cada chamada. Nenhuma porta de servidor está escrita no código do cliente: ele só conhece o Serviço de Nomes (`localhost:50050`).

**No código:** `nameservice/NameServiceServer.java`, `server/CinemaServer.java`, `client/CinemaClient.java`.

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

**O que mostra:** o que acontece quando o sistema sobe, antes de qualquer reserva.

**Como ler (de cima para baixo, no tempo):**
- Passos 1 a 4: cada instância, ao iniciar, chama `RegisterServer` informando host e porta, e recebe `ok`. O Serviço de Nomes guarda isso numa lista em memória (`ServerRegistry`).
- Passos 5 e 6: o cliente chama `GetServers` (com deadline de 2 s) e recebe a lista `[localhost:50051, localhost:50052]`.
- A nota final é importante: o cliente cria **um `ManagedChannel` por servidor, uma única vez**, e reaproveita esse canal em todas as chamadas, como o enunciado pede.

**Para a apresentação:**
- A lista do `ServerRegistry` também é um recurso compartilhado: vários servidores podem se registrar ao mesmo tempo, por isso `registrar`, `remover` e `listar` são `synchronized`.
- Quando o servidor recebe o comando `sair`, ele chama `UnregisterServer` e sai da lista. Se o processo cair sem avisar, o registro fica, mas o Health Check (diagrama 6) impede que o cliente use esse servidor.
- Uma instância que sobe depois do cliente aparece com a opção `2` do menu (atualizar lista).

**No código:** `server/NameServiceRegistrar.java`, `nameservice/ServerRegistry.java`, `client/NameServiceClient.java`.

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

**O que mostra:** o caminho completo de **uma** reserva, do clique no menu até a resposta.

**Como ler:**
- O cliente pede ao `LoadBalancer` o próximo servidor saudável.
- O `LoadBalancer` avança o índice do rodízio (`avancarIndice()`, a única parte `synchronized`) e consulta a saúde daquele servidor com deadline de 2 s.
- O bloco `alt` mostra os três desfechos possíveis:
  - **SERVING:** a reserva é enviada (também com deadline de 2 s); no servidor, `reservar()` é `synchronized`; a resposta volta com o nome da instância que atendeu e o total de reservas.
  - **NOT_SERVING, erro ou deadline:** o servidor é pulado e o próximo da lista é testado.
  - **Nenhum saudável:** o cliente mostra "Nenhum servidor saudável disponível" e continua funcionando.

**Para a apresentação:** existem **duas** regiões críticas diferentes: o índice do rodízio no **cliente** (várias threads do cliente pedem o próximo servidor) e o mapa de assentos no **servidor** (várias requisições chegam ao mesmo tempo). Cada uma tem seu `synchronized`, e nenhum deles envolve chamada de rede.

**No código:** `client/LoadBalancer.java`, `client/CinemaClient.java` (método `reservar`), `server/CinemaServiceImpl.java`.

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

**O que mostra:** a lógica do método mais importante do cliente, `proximoServidorSaudavel()`, que junta round-robin e health check.

**Como ler:**
- O laço tenta no máximo **n** servidores (n = tamanho da lista), para nunca ficar girando para sempre.
- A cada volta: avança o índice circular `índice = (índice + 1) % n` dentro do `synchronized` e, **fora do lock**, faz o `Health.Check`.
- Se a resposta for `SERVING`, devolve o servidor. Se for `NOT_SERVING`, `DEADLINE_EXCEEDED` ou `UNAVAILABLE`, registra no log o motivo e tenta o próximo.
- Se todos falharem, devolve `null`, e quem chamou avisa o usuário.

**Para a apresentação:** a pergunta clássica é *por que o `Health.Check` não está dentro do `synchronized`?* Porque é uma chamada de rede que pode levar até 2 s; se ficasse dentro do lock, todas as threads do cliente esperariam umas pelas outras, e as requisições seriam atendidas uma de cada vez. O lock protege só o que é realmente compartilhado: o índice. Essa estrutura é a mesma do exemplo do enunciado (seção 3.5).

**No código:** `client/LoadBalancer.java` (`avancarIndice`, `proximoServidorSaudavel`, `motivoDeNaoEstarSaudavel`).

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

**O que mostra:** a diferença entre proteger o recurso **dentro de uma instância** (obrigatório) e **entre instâncias** (bônus).

**Como ler:**
- **Modo local (padrão):** várias threads de uma instância chamam `reservar()`. O `synchronized` garante que "ver se está livre e gravar" aconteça como uma operação só, então dentro de uma instância o assento A1 é reservado uma única vez. Mas a instância 50052 tem **outro** `HashMap`, em **outro** processo: lá A1 também está livre.
- **Modo `--redis` (bônus):** as duas instâncias gravam no mesmo Redis com `SET assento:sessao:A1 cliente NX` (grava só se a chave não existir). O Redis executa um comando por vez, então só o primeiro consegue: A1 é reservado uma vez no cluster inteiro.

**Para a apresentação:**
- No teste de concorrência do menu (opção `6`, 20 threads no assento A1), o resultado em modo local é **2 conseguiram, 18 falharam**: uma reserva em cada instância. Isso não é erro, é a demonstração de que cada instância tem sua própria memória (D9).
- O `synchronized` vale só para threads da **mesma JVM**. Dois processos têm dois locks independentes; para coordenar processos é preciso algo de fora, compartilhado, como o Redis.
- Quais dados precisariam ser compartilhados? O mapa de assentos de cada sessão e o contador de reservas.

**No código:** `server/LocalSeatRepository.java`, `server/RedisSeatRepository.java` (comentário no topo), `client/ConcurrencyTester.java`.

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

**O que mostra:** os estados por que um servidor passa e como o cliente reage a cada um. É o mapa das demonstrações de falha.

**Como ler:**
- **SERVING:** estado normal, depois de subir e se registrar.
- **NOT_SERVING:** comando `off` no console do servidor. O processo continua no ar, mas o Health Check responde que não deve receber tráfego, e o cliente o pula. O comando `on` volta para SERVING e o servidor retorna ao rodízio (D4).
- **Lento:** comando `lento`. Cada chamada demora 3 s, mais que o deadline de 2 s, e o cliente recebe `DEADLINE_EXCEEDED`, mostra a mensagem e segue (D7). O comando `normal` desliga.
- **Fora:** `sair` (encerramento limpo, que remove o registro) ou queda do processo. O cliente recebe `UNAVAILABLE` no Health Check e pula o servidor (D5). Se todos estiverem fora ou NOT_SERVING: "Nenhum servidor saudável disponível" (D6).

**Para a apresentação:** o deadline faz o cliente parar de esperar, mas o servidor continua processando. Por isso, no modo lento, o servidor confere se o cliente desistiu (`Context.current().isCancelled()`) **depois** da espera e **antes** de gravar: se desistiu, não grava e loga `DESISTIU A1 (deadline do cliente)`, evitando a reserva fantasma (implementação em andamento, a confirmar). Boa observação sobre sistemas distribuídos: timeout não é o mesmo que falha.

**No código:** `server/ServerConsole.java` (comandos), `server/CinemaServiceImpl.java` (modo lento), `client/CinemaClient.java` (`descreverErro`).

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

**O que mostra:** todas as classes do projeto, separadas pelos quatro pacotes (`nameservice`, `server`, `client`, `ui`), e quem usa quem.

**Como ler:**
- **`nameservice`:** `NameServiceServer` (o `main`) sobe o `NameServiceImpl` (as chamadas gRPC), que guarda os dados no `ServerRegistry`.
- **`server`:** `CinemaServer` (o `main`) monta tudo: o `CinemaServiceImpl` (reservas), o `NameServiceRegistrar` (registro no Serviço de Nomes) e o `ServerConsole` (comandos `off`/`on`/`lento`). O `CinemaServiceImpl` depende da **interface** `SeatRepository`, que tem duas implementações: `LocalSeatRepository` (memória) e `RedisSeatRepository` (Redis). A `Sala` define os assentos válidos (A1 a E8).
- **`client`:** `CinemaClient` (o `main` com o menu) usa o `NameServiceClient` para descobrir servidores, o `LoadBalancer` para escolher, cada `ServerConnection` para falar com um servidor, e o `ConcurrencyTester` para o teste com várias threads. O `AutoBalancedClient`, o `NameServiceResolver` e o `NameServiceResolverProvider` são o extra, com balanceamento automático do gRPC. O `ClientMenu` é o menu do cliente; o `ResultadoReserva` e o `VerificadorDeVendas` guardam e conferem o resultado de cada reserva (venda dupla).
- **`ui`:** `CineTicketApp` (o `main`) abre a janela com os painéis e o `GerenciadorCluster`, que é dono dos processos (`ProcessoServidor`). `Tema` e `Apoio` são utilitários visuais (cores, botões, cabeçalho de tabela); detalhes no diagrama 9.

**Para a apresentação:** cada classe tem uma responsabilidade só, e o nome diz qual é. A interface `SeatRepository` é o que permite trocar memória local por Redis com um único argumento (`--redis`), sem mudar o serviço. Os contratos entre cliente e servidor ficam nos arquivos `.proto` (`src/main/proto/`), de onde o gRPC gera as classes do pacote `cineticket.grpc`.

**Nos testes:** cada pacote tem testes em `src/test/java/` (a contagem atual está em `docs/status.md`), que usam servidores gRPC dentro do próprio processo (`InProcessServerBuilder`), sem precisar abrir portas.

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

**O que mostra:** onde fica a **zona crítica** quando há mais de um servidor. O cliente distribui as reservas por round-robin entre o Servidor A (50051) e o Servidor B (50052); os dois podem receber, ao mesmo tempo, um pedido para o mesmo assento A1. A decisão "A1 está livre? então é meu" precisa acontecer num lugar só, compartilhado pelos dois: o estado central no Redis.

**Como ler:**
- **Zona crítica:** é o trecho "verificar se o assento está livre e gravar o dono" (e somar 1 no contador). Se dois pedidos executarem esse trecho intercalados, os dois veem A1 livre e os dois vendem: **venda dupla**.
- **Modo `--redis`:** os dois servidores executam a zona crítica no Redis. `SET ... NX` só grava se a chave não existir, e o Redis executa um comando (ou um script Lua) por vez, então só o primeiro pedido grava; o segundo recebe "ocupado". O script Lua junta o `SET NX` e o `INCR` do contador numa operação só, para que uma queda entre os dois comandos não deixe o contador errado. Venda confirmada não tem TTL (não expira).
- **Modo local (sem `--redis`, linhas tracejadas):** cada servidor guarda os assentos no seu próprio `HashMap`, protegido por `synchronized`. Isso é atômico só **dentro de uma JVM**: entre A e B não há lock comum, então A1 pode ser vendido uma vez em cada servidor. É a demonstração D9 e o que a D12 detecta como venda dupla.
- **Redis fora do ar:** o servidor responde `UNAVAILABLE` ("estado central indisponível") e **não** cai para a memória local, porque isso reabriria a venda dupla (falhar fechado).

**Para a apresentação:** o `synchronized` resolve a concorrência entre threads; a concorrência entre processos precisa de um árbitro de fora. Na interface (painel de concorrência), o mesmo disparo de N threads em A1 mostra "VENDA DUPLA" no modo local e "OK: A1 vendido 1 vez" no modo `--redis` (resultado da execução: a confirmar depois da implementação).

**No código:** `server/RedisSeatRepository.java` (script Lua e comentário de por que é atômico), `server/LocalSeatRepository.java` (comentário "atômico só nesta JVM"), `server/CinemaServiceImpl.java` (`UNAVAILABLE` com Redis fora), `client/VerificadorDeVendas.java` (veredito).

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

**O que mostra:** a interface gráfica como dona do cluster: o `GerenciadorCluster` inicia o Serviço de Nomes e os servidores como processos filhos (`ProcessoServidor`), manda os comandos do `ServerConsole` pelo stdin deles e usa o mesmo `LoadBalancer` do cliente de linha de comando para as reservas e a leitura dos assentos.

**Como ler:**
- Os painéis não falam com os processos direto: tudo passa pelo `GerenciadorCluster`.
- No `PainelCluster`, `Derrubar` mata o processo sem aviso e `Reiniciar` sobe de novo o servidor selecionado, se o processo estiver parado (usa `adicionarServidor` na mesma porta).
- No `PainelConcorrencia`, `Limpar resultados` esvazia a tabela, o veredito e o resumo; não mexe nos assentos nem no Redis.
- A saída dos processos filhos vai para o `PainelLog`, filtrada pelo `FiltroLog`.

**Para a apresentação:** a interface não substitui o cliente de linha de comando: usa as mesmas classes (`LoadBalancer`, `ServerConnection`, `ConcurrencyTester`, `VerificadorDeVendas`). Ao fechar a janela, todos os processos filhos são encerrados.

**No código:** `src/main/java/cineticket/ui/` (`GerenciadorCluster`, `ProcessoServidor`, `Painel*`); classes em `docs/modulos.md`, módulo 5.
