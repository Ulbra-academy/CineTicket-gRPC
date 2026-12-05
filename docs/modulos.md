# Módulos de desenvolvimento: CineTicket gRPC

Situação em 04/12/2026. Tudo abaixo está implementado; `./mvnw -B test`: 75 testes, 0 falhas, 1 pulado (o `InterfaceIntegracaoTest`, que roda só quando pedido). Requisitos em `docs/requisitos.md` (RF = requisito funcional, EX = extra, P = princípio do código).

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
| `LocalSeatRepository` | `SeatRepository` em memória: `HashMap` de `"sessao:assento" -> cliente` + contador `int`; `reservar`, `listarReservados`, `totalReservas` são `synchronized`. Atômico só nesta JVM: entre instâncias, ver Redis |
| `CinemaServiceImpl` | `CinemaServiceGrpc.CinemaServiceImplBase`. Recebe `SeatRepository` e o nome da instância (`"localhost:50051"`). `reservarAssento`: valida com `Sala.existe`, reserva, responde `sucesso/mensagem/servidor/total_reservas`, log `[50051] RESERVADO A1 para cliente-3` ou `[50051] OCUPADO A1`. `listarAssentos`: todos os assentos de `Sala`, `"LIVRE"` ou o cliente. Campo `volatile boolean lento`: quando true, cada chamada faz `Thread.sleep(3000)` antes de responder (demonstração de deadline). Depois da espera, se o cliente já desistiu (`Context.current().isCancelled()`), responde `CANCELLED` sem gravar; exceção do repositório (Redis fora) vira `UNAVAILABLE` |
| `NameServiceRegistrar` | Abre canal para o Serviço de Nomes; `registrar()` e `remover()` com deadline de 2 s; falha vira log, não derruba o servidor |
| `ServerConsole` | Lê comandos do `System.in` numa thread: `off` (NOT_SERVING), `on` (SERVING), `lento`, `normal`, `status`, `sair`. Recebe `HealthStatusManager` e `CinemaServiceImpl`. Lógica de comando num método testável `executar(String comando)` que devolve a mensagem |
| `CinemaServer` | `main(args)`: `<porta> [--nomes host:porta] [--redis host:porta]`. Monta o repositório (local, ou `new RedisSeatRepository(host, porta)` se `--redis`), registra `CinemaServiceImpl` + `HealthStatusManager.getHealthService()` com status SERVING, registra no Serviço de Nomes, shutdown hook que remove o registro, inicia o `ServerConsole` |

Testes: `LocalSeatRepositoryTest` (100 threads no mesmo assento → 1 sucesso; 40 threads em assentos diferentes → contador 40), `CinemaServiceImplTest` (in-process: reservar, ocupado, assento inexistente, listar, modo lento; `reservaComDeadlineEstouradoNaoFicaGravada`, `repositorioForaDoArViraUnavailable`), `ServerConsoleTest` (`off`/`on` mudam o status do `HealthStatusManager`; `lento`/`normal`).

## Módulo 3: `cineticket.client` (RF11–RF17, round-robin manual)

| Classe | Papel |
|---|---|
| `NameServiceClient` | `buscarServidores()`: chama `GetServers` com deadline 2 s, devolve `List<ServerInfo>`; erro → lista vazia + mensagem |
| `ServerConnection` | Um servidor: `ManagedChannel` + `CinemaServiceBlockingStub` + `HealthBlockingStub`, criados **uma vez**; `nome()` = `"host:porta"`; `fechar()`. Construtor alternativo que recebe um `ManagedChannel` pronto (para testes) |
| `LoadBalancer` | `List<ServerConnection>`; `private synchronized int avancarIndice()`; `ServerConnection proximoServidorSaudavel()` com `Health.Check` (deadline 2 s) **fora** do lock; null se nenhum saudável. Log de servidor pulado e motivo (NOT_SERVING, DEADLINE_EXCEEDED, UNAVAILABLE) |
| `CinemaClient` | `main(args)`: `[host:porta do Serviço de Nomes]`, padrão `localhost:50050`. Menu de console: 1 listar servidores, 2 atualizar lista, 3 reservar assento, 4 ver assentos, 5 enviar N reservas seguidas, 6 teste de concorrência, 0 sair. Métodos `reservar(...)` e `listarAssentos(...)`: escolhem servidor pelo `LoadBalancer`, chamam com deadline de 2 s, tratam `DEADLINE_EXCEEDED` / `UNAVAILABLE` e "nenhum servidor saudável". `reservarDetalhado(...)` devolve um `ResultadoReserva`; `reservar(...)` monta o texto a partir dele |
| `ConcurrencyTester` | Teste de concorrência: N threads (`ExecutorService`) tentando reservar o **mesmo** assento e/ou assentos diferentes; imprime quantas conseguiram, quantas falharam e qual instância atendeu cada uma. `tentarReservar` usa `CinemaClient.reservarDetalhado` e guarda uma lista sincronizada, lida com `resultados()` |
| `ClientMenu` | Menu de console do `CinemaClient` (opções 0 a 6). A opção `6` imprime o veredito do `VerificadorDeVendas` |
| `ResultadoReserva` | Resultado de uma tentativa: cliente, assento, servidor que atendeu, sucesso, mensagem ou código de erro, tempo em ms. Sem Swing |
| `VerificadorDeVendas` | Recebe os `ResultadoReserva`, conta vendas por assento e aponta os assentos vendidos mais de uma vez (e por quais servidores). Erros não contam como venda. Sem Swing |

Testes (com servidores in-process falsos + `HealthStatusManager`): `LoadBalancerTest` (alterna entre 2 servidores; pula NOT_SERVING e volta quando SERVING; null quando todos fora; servidor fechado é pulado), `CinemaClientTest` (reserva identifica a instância; deadline estourado é tratado sem exceção; nenhum saudável gera mensagem), `ConcurrencyTesterTest` (inclui `resultadosRegistramServidorQueAtendeu`), `VerificadorDeVendasTest`: vendas por assento, duplicidade detectada, erro não conta.

## Módulo 4: extras (EX1, EX2)

| Classe | Papel |
|---|---|
| `cineticket.server.RedisSeatRepository` | `SeatRepository` com Jedis (`JedisPooled`): `reservar` = `SET assento:<sessao>:<assento> <cliente> NX` (atômico entre instâncias) + `INCR reservas:total` (os dois num script Lua só, via `eval`, sem TTL); `listarReservados` = `KEYS`/`SCAN` do prefixo da sessão; `totalReservas` = `GET reservas:total`. Comentário explicando por que `synchronized` não basta entre processos |
| `cineticket.client.NameServiceResolverProvider` + `NameServiceResolver` | `NameResolver` do gRPC para o esquema `nomes://host:porta`: consulta `GetServers` e entrega os endereços ao canal |
| `cineticket.client.AutoBalancedClient` | `main(args)`: um só `ManagedChannel` para `nomes://localhost:50050` com service config `{"loadBalancingConfig":[{"round_robin":{}}],"healthCheckConfig":{"serviceName":""}}`; envia N reservas e mostra qual instância atendeu. Não substitui o cliente manual |

Testes: `RedisSeatRepositoryTest` (só roda se houver Redis em `localhost:6379`: `Assumptions`; dois repositórios = duas instâncias → mesmo assento reservado uma vez só; concorrência; `contadorBateComReservasSobConcorrencia`: 40 threads, 2 instâncias, contador = 40), `AutoBalancedClientTest` (in-process ou portas locais: distribui entre 2 servidores).

`src/test/java/cineticket/ClusterConcorrenciaTest`: `clusterLocalVendeDuasVezes` (2 `CinemaServiceImpl` in-process, cada um com seu `LocalSeatRepository`, 20 threads em A1 → 2 sucessos e o `VerificadorDeVendas` acusa A1; documenta a D9/D12) e `clusterComEstadoCentralVendeUmaVez` (repositório compartilhado → 1 sucesso; variante com 2 `RedisSeatRepository` sob `Assumptions`).

## Módulo 5: `cineticket.ui` (EX3, interface Swing)

Swing puro, sem dependência nova; toda chamada gRPC roda em `SwingWorker` para não travar a tela. Tema escuro com o Nimbus do JDK. Barras de controles em várias linhas curtas (`Apoio.linha`/`Apoio.pilha`), para nenhum botão ser cortado; janela com mínimo de 1200x800. Meta de ~150 linhas por classe (P3; os painéis têm até ~195).

| Classe | Papel |
|---|---|
| `CineTicketApp` | `main`: aplica o `Tema`, redireciona `System.out` para o `PainelLog`, monta o `JFrame` com os 4 painéis (`criarJanela`, também usado pelo teste) e sobe o cluster |
| `Tema` | Tema escuro: cores do Nimbus trocadas pelo `UIManager` (fundo #2B2B2B/#1E1E1E, texto claro); constantes de verde/vermelho para assento livre/vendido e para OK/erro e cores dos botões; fundo de combos escuro desenhado por `Painter` (o Nimbus clareava a cor base e o texto branco ficava sem contraste) |
| `Apoio` | `SwingWorker` com resultado na EDT (erro no log ou para quem chamou), botões com nome (escuros, texto branco, hover; `botaoSimples` fica sem estilo, usado pelos assentos que têm cor própria), cabeçalho escuro das tabelas (`cabecalhoEscuro`), linhas de controles e moldura dos painéis |
| `FiltroLog` | Sem Swing: esconde as linhas `LISTOU assentos` (refresh a cada 3 s) e uma linha `pulado:` igual a outra mostrada há menos de 5 s; "mostrar tudo" desliga o filtro |
| `ProcessoServidor` | Um processo filho: `ProcessBuilder(java.home/bin/java, -Xmx64m, -cp, java.class.path, cineticket.server.CinemaServer, porta, [--redis localhost:6379])`, ou o `NameServiceServer` (50050). Escreve no stdin os comandos do `ServerConsole` (`off`, `on`, `lento`, `normal`, `sair`); uma thread lê o stdout e manda para o log com o prefixo da porta (`rotular`, sem repetir o prefixo que o servidor já escreve). `derrubar()` = `destroyForcibly()` (queda sem aviso) |
| `GerenciadorCluster` | Inicia nomes + 50051 + 50052, adiciona servidor, alterna o modo Local/Redis (reinicia os servidores), testa "Redis no ar?" (socket em 6379); `encerrarTudo()` no fechamento da janela e num shutdown hook |
| `PainelCluster` | Modo Local/Redis + "Aplicar modo" + "Redis no ar"; tabela porta/processo/saúde/modo; botões `off`, `on`, `lento`, `normal`, `sair`, `Derrubar` (queda sem aviso) e `Reiniciar` (sobe de novo o servidor selecionado se o processo estiver parado) no servidor selecionado, "Nova porta" + `Adicionar`, `Atualizar lista`; aviso do modo |
| `PainelAssentos` | Grade 5x8 (A1..E8) verde/vermelho; seletor "via round-robin" ou "visão do servidor X" (`ListarAssentos` direto numa `ServerConnection`), relida a cada 3 s (erro de leitura vai para o rótulo, não para o log); botões `Reservar selecionado`, `6 seguidas`, `Atualizar` |
| `PainelConcorrencia` | N threads, assento, mesmo/diferentes, sessão nova; Disparar; `Limpar resultados` (esvazia tabela, veredito e resumo); tabela cliente/assento/servidor/resultado/ms; resumo por servidor; veredito do `VerificadorDeVendas` (verde `OK: A1 vendido 1 vez` / vermelho `VENDA DUPLA: ...`), conferido com `ListarAssentos` de cada servidor |
| `PainelLog` | `JTextArea` escuro com a saída da interface e dos processos filhos, filtrada pelo `FiltroLog`; `Limpar log`, caixa "mostrar leituras e repetições", contador de ocultas; guarda as últimas 3000 linhas |

Execução: `java -cp target/classes:<classpath.txt> cineticket.ui.CineTicketApp [--redis [host:porta]]` (no Windows, `;` no classpath), pelos scripts `scripts/5-interface.bat` e `scripts/interface-linux.sh`. No Windows via WSL2: `docs/windows-wsl.md`.

Testes: `ProcessoServidorTest` (linha de comando dos processos, prefixo do log), `FiltroLogTest` (leitura oculta, reservas/erros visíveis, `pulado` repetido, mostrar tudo) e `InterfaceIntegracaoTest`: abre a janela real com processos reais e aciona os botões (`doClick` na EDT): Disparar em Redis (1 venda, `OK`) e em Local (2 vendas, `VENDA DUPLA`), `6 seguidas`, visão fixa, reservar, `off`/`on`, `lento`/`normal`, trocar modo, `sair`, `Adicionar`, `Atualizar lista`, `Derrubar`, botões inteiros a 1200x800, log sem `LISTOU`, fechamento sem processos nem portas sobrando; salva PNGs da janela. Só roda com `./mvnw -B test -Dtest=InterfaceIntegracaoTest -Dinterface.integracao=true` (precisa de tela e Redis).
