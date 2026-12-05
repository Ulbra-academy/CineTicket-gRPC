# CineTicket gRPC

Sistema distribuído de reserva de assentos de cinema em **Java + gRPC**, trabalho de Sistemas Paralelos e Distribuídos (gRPC client-side load balancing).

![Arquitetura](arquitetura.jpg)

- **Serviço de Nomes** (porta 50050): diz **onde** estão os servidores.
- **Health Check** (`grpc.health.v1.Health`): diz **quais** servidores estão saudáveis.
- **Round-robin no cliente**: decide **para qual** servidor vai cada chamada.
- Cada servidor protege o mapa de assentos com `synchronized`, que vale só dentro de uma JVM: sem Redis, com 2 servidores, o mesmo assento pode ser vendido uma vez em cada (demonstração D9). Com `--redis`, o estado fica central e a reserva é atômica no cluster (script Lua com `SET NX`, bônus). **Para o cluster, use `--redis`.**

Mais detalhes: [`docs/diagramas-explicados.md`](docs/diagramas-explicados.md) (diagramas com explicações), [`docs/modulos.md`](docs/modulos.md) (classes), [`docs/requisitos.md`](docs/requisitos.md) (requisitos e demonstrações).

## Requisitos

- JDK 21. O caminho padrão está em `scripts/ambiente.bat` (`%USERPROFILE%\tools\jdk-21.0.12.1+1`); se `JAVA_HOME` já estiver definido, ele é usado.
- Maven **não** precisa estar instalado: o projeto usa o Maven Wrapper (`mvnw.cmd`).
- Opcional (bônus): Redis em `localhost:6379`, por exemplo `docker run -d --name cineticket-redis -p 6379:6379 redis:7`.

## Windows via WSL2 (recomendado no PC Windows)

Guia completo, com comandos e problemas comuns: [`docs/windows-wsl.md`](docs/windows-wsl.md). Resumo, dentro do Ubuntu do WSL2:

```bash
sudo apt install -y openjdk-21-jdk git            # ou JDK 21 pelo SDKMAN
sudo apt install -y redis-server && sudo service redis-server start   # ou Docker Desktop
cd ~ && git clone https://github.com/Ulbra-academy/CineTicket-gRPC.git && cd CineTicket-gRPC
chmod +x mvnw scripts/*.sh
./mvnw -B test
./mvnw -q -B compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
scripts/demo-linux.sh "$PWD"          # demonstrações D1-D11
scripts/interface-linux.sh --redis    # interface Swing (Windows 11: WSLg; Windows 10: VcXsrv + DISPLAY)
```

Clone em `~` (filesystem do WSL), não em `/mnt/c`: lá o build é lento e o `chmod +x` do `mvnw` não vale. Os passos próprios do Windows (WSL, WSLg, VcXsrv, Docker Desktop) **não foram validados em Windows real**; os comandos Linux foram executados em Linux nativo em 04/12/2026.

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

## Interface gráfica

A interface Swing sobe e controla o cluster sozinha (Serviço de Nomes e servidores como processos filhos), sem abrir um terminal por componente:

```bat
scripts\compilar.bat
scripts\5-interface.bat                 :: modo Local
scripts\5-interface.bat --redis         :: modo Redis (localhost:6379)
```

No Linux/WSL: `scripts/interface-linux.sh [--redis]` (depois de compilar, ver acima).

Tema escuro (Nimbus do JDK, sem dependência nova); janela com mínimo de 1200x800, redimensionável. Painéis:

- **Cluster**: modo Local/Redis + "Aplicar modo" (reinicia os servidores) e o indicador "Redis no ar"; tabela porta/processo/saúde/modo; selecione um servidor na tabela e use `off`, `on`, `lento`, `normal`, `sair`, `Derrubar` (queda sem aviso), `Reiniciar` (sobe de novo o servidor selecionado depois de `Derrubar` ou `sair`); "Nova porta" + `Adicionar`; `Atualizar lista`.
- **Assentos**: grade A1..E8 (verde = livre, vermelho = vendido) lida pelo round-robin ou pela visão de um servidor; clique um assento e `Reservar selecionado`; `6 seguidas` (A1..A6 pelo round-robin).
- **Concorrência**: N threads no mesmo assento (ou em assentos diferentes), `Disparar`; tabela de chamadas com o servidor que atendeu e veredito `OK` (verde) ou `VENDA DUPLA` (vermelho); `Limpar resultados` esvazia a tabela e o veredito.
- **Log**: saída da interface e dos processos. As leituras periódicas (`LISTOU assentos`) e os `pulado:` repetidos ficam ocultos; a caixa "mostrar leituras e repetições" mostra tudo.

Ao fechar a janela (ou Ctrl+C no terminal), todos os processos filhos são encerrados.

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

Testes com JUnit 5 + gRPC in-process: em 04/12/2026, **75 testes, 0 falhas, 1 pulado** (com Redis no ar). Os testes do Redis só rodam se houver Redis em `localhost:6379`; sem ele, são pulados. O pulado é o `InterfaceIntegracaoTest`: abre a interface com processos reais e clica os botões; roda só quando pedido e precisa de tela e Redis:

```bash
./mvnw -B test -Dtest=InterfaceIntegracaoTest -Dinterface.integracao=true   # PNGs em target/capturas-interface/
```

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
                                AutoBalancedClient, NameServiceResolver(Provider),
                                ClientMenu, ResultadoReserva, VerificadorDeVendas
  ui/                           CineTicketApp, ProcessoServidor, GerenciadorCluster,
                                PainelCluster, PainelAssentos, PainelConcorrencia, PainelLog,
                                FiltroLog, Tema, Apoio
src/test/java/cineticket/       testes de cada pacote
scripts/                        .bat da demonstração, demo-linux.sh, interface-linux.sh
docs/                           requisitos, módulos, diagramas, status, windows-wsl
```

## Autor

Danilo Fernandes
