# Roteiro de apresentação: CineTicket gRPC

Situação em 04/12/2026. Demonstração completa de 04/12.
As demonstrações D1–D11 foram executadas com processos reais em 27/11 e de novo em 04/12/2026 (`scripts/demo-linux.sh`, Linux), incluindo o Redis (D10). A interface Swing e a D12 (seções 2.1 e 2.2) foram exercitadas em 04/12 pelo `InterfaceIntegracaoTest` (janela real, processos reais, botões acionados por código; Linux). **Nada foi executado em Windows ainda**: no PC Windows, usar o WSL2 (`docs/windows-wsl.md`) e ensaiar antes.

## Antes de começar (5 min antes)

1. `scripts\compilar.bat`
2. Abrir 4 terminais (de preferência lado a lado) e `docs\diagramas-explicados.html` no navegador.
3. Fechar instâncias antigas (Ctrl+C) para começar com a sala vazia: o estado fica na memória de cada servidor.
4. Para D10 e D12: `docker start cineticket-redis` (Redis em `localhost:6379`; no WSL sem Docker: `sudo service redis-server start`). Para a grade da interface começar sem assentos vermelhos: `docker exec cineticket-redis redis-cli FLUSHALL`.

## 1. Arquitetura (2 min)

Mostrar `arquitetura.jpg` ou o diagrama 1 de `docs/diagramas-explicados.html` (cada diagrama tem o texto do que falar). Frase-chave do enunciado:
**Serviço de Nomes diz ONDE, Health Check diz QUAIS, round-robin decide PARA QUAL.**

## 2. Demonstração ao vivo

| # | Fazer | Mostrar / falar |
|---|---|---|
| D1 | Terminal 1: `scripts\1-servico-de-nomes.bat`; terminais 2 e 3: `scripts\2-servidor.bat 50051` e `50052` | Log `[NOMES] instância localhost:5005x registrada` |
| D2 | Terminal 4: `scripts\3-cliente.bat` | Lista vinda do Serviço de Nomes; **nenhuma porta de servidor no código do cliente** |
| D3 | Cliente: `5` → `6` | Respostas alternam `[localhost:50051]`, `[localhost:50052]`… (round-robin) |
| D8 | Cliente: `6` → `20` | Mesmo assento A1: **2 conseguiram** (1 por instância) e 18 falharam; 20 assentos diferentes: 20 conseguiram, sem perda |
| D9 | Mesmo resultado do D8 | Cada instância tem sua memória: A1 reservado uma vez **em cada** instância. Para ser 1 no cluster, o mapa de assentos e o contador teriam que ser compartilhados → Redis (bônus) |
| D4 | Servidor 50051: `off`; cliente: `5` → `4` | `[CLIENTE] servidor localhost:50051 pulado: NOT_SERVING`; tudo vai para 50052. Depois `on` → volta ao rodízio |
| D7 | Servidor 50052: `lento`; cliente: `5` → `2` | `demorou mais de 2 s (DEADLINE_EXCEEDED)` e o cliente segue. Depois `normal` |
| D6 | `off` nos dois servidores; cliente: `5` → `2` | `Nenhum servidor saudável disponível` (o cliente não trava). Depois `on` |
| D5 | Fechar a janela do servidor 50051 (queda); cliente: `5` → `4` | `pulado: UNAVAILABLE`; o cliente continua com a 50052 |
| — | Servidor: `sair` | `removido do Serviço de Nomes` (saída limpa; numa queda o registro fica, e o Health Check é que protege o cliente) |
| D10 | Servidores com `--redis localhost:6379`; cliente: `6` → `20` | Mesmo assento A1: **1 conseguiu** no cluster inteiro; respostas vindas das duas portas |
| D11 (extra) | Com 2 servidores no ar: `scripts\4-cliente-automatico.bat 6` | O mesmo resultado só com configuração do gRPC (`round_robin` + `healthCheckConfig`) |

### 2.1 Interface Swing (EX3)

Abrir com `scripts\5-interface.bat [--redis]` (Linux/WSL: `scripts/interface-linux.sh [--redis]`). A interface sobe e controla os processos; não precisa dos 4 terminais. Os comandos `off`/`on`/`lento`/`normal`/`sair`/`Derrubar` agem no servidor **selecionado na tabela** do painel Cluster. O log esconde as leituras periódicas (`LISTOU`); para mostrá-las, marque "mostrar leituras e repetições".

| Passo | Fazer | Mostrar / falar |
|---|---|---|
| 1 | Abrir a interface (sobe nomes 50050 + 50051 + 50052 sozinha) | Tabela porta/processo/saúde/modo; log com prefixo da porta, como nos terminais |
| 2 | Painel Assentos: "6 seguidas" (via round-robin) | A1..A6 ficam vermelhos; log alterna 50051/50052 (D3) |
| 3 | Assentos: trocar a "Visão" para 50051 e 50052 | No modo local, cada servidor mostra só as suas vendas (D9) |
| 4 | Cluster: `off` na 50051, reservar; depois `on` | Pulado por `NOT_SERVING` (D4) |
| 5 | Cluster: `lento` na 50052, reservar; depois `normal` | `DEADLINE_EXCEEDED`; log do servidor `DESISTIU A1` e A1 continua LIVRE (D7) |
| 6 | Cluster: "Nova porta" 50053 + `Adicionar`; `Atualizar lista` | Nova porta entra no rodízio |
| 7 | Cluster: `Derrubar` na 50053 (ou 50051) e "6 seguidas" | `pulado: UNAVAILABLE`, o cliente segue com as outras (D5) |
| 8 | Fechar a janela | Todos os processos filhos encerrados (portas 50050–50052 livres) |

### 2.2 D12: venda dupla detectada no modo local e ausente no `--redis`

| Passo | Fazer | Resultado (passos 1 e 2 obtidos em 04/12, Linux) |
|---|---|---|
| 1 | Interface, modo **Local**. Painel Concorrência: 20 threads, assento A1, "mesmo assento", sessão nova; Disparar | 2 sucessos (um por servidor); veredito vermelho `VENDA DUPLA: A1 vendido 2x (localhost:50051, localhost:50052)` + "Modo LOCAL: cada servidor vendeu o próprio assento" |
| 2 | Cluster: modo **Redis** + "Aplicar modo" (reinicia os servidores; "Redis no ar" verde) e Disparar de novo com sessão nova | 1 sucesso, chamadas atendidas pelas duas portas; veredito verde `OK: A1 vendido 1 vez` |
| 3 | Ler o resumo abaixo do veredito ("Conferência com ListarAssentos de cada servidor") | No Local, cada porta mostra um dono diferente para A1; no Redis, as duas mostram o mesmo. A grade de assentos mostra a `sessao-1`, não a sessão do disparo: para ver na grade, desmarque "sessão nova a cada disparo" |
| Sem interface | Cliente de console, opção `6` | Imprime o mesmo veredito do `VerificadorDeVendas` |

Falar: o `synchronized` protege a zona crítica entre threads de uma JVM; entre processos, o árbitro é o Redis (script Lua com `SET NX` + `INCR`). Mostrar o diagrama 8 de `docs/diagramas-explicados.html`. Se o Redis cair, o servidor responde `UNAVAILABLE` em vez de vender pelo estado local (falhar fechado).

## 3. Código para mostrar (abrir no editor)

| Ponto | Arquivo | O que destacar |
|---|---|---|
| Round-robin + health | `client/LoadBalancer.java` | Só `avancarIndice()` é `synchronized`; `Health.Check` com deadline fora do lock (igual ao exemplo do enunciado) |
| Região crítica do servidor | `server/LocalSeatRepository.java` | `reservar` `synchronized`: verificar-e-gravar é uma operação só |
| Deadline e falhas | `client/CinemaClient.java` (`reservar`, `descreverErro`) | `withDeadlineAfter(2, SECONDS)`; `DEADLINE_EXCEEDED` e `UNAVAILABLE` viram mensagem |
| Health no servidor | `server/CinemaServer.java`, `server/ServerConsole.java` | `HealthStatusManager`; comandos `off`/`on` |
| Registro | `server/NameServiceRegistrar.java`, `nameservice/ServerRegistry.java` | Registro ao subir, remoção ao sair; lista `synchronized` |
| Bônus | `server/RedisSeatRepository.java` | Script Lua `SET ... NX` + `INCR`: por que `synchronized` não serve entre processos |
| Interface | `ui/CineTicketApp.java`, `ui/ProcessoServidor.java`, `client/VerificadorDeVendas.java` | Servidores como processos filhos; `SwingWorker`; veredito de venda dupla |

## 4. Pontos que o professor pode perguntar

- **Por que o `Health.Check` fica fora do `synchronized`?** É chamada de rede; dentro do lock, todas as requisições do cliente seriam atendidas uma de cada vez.
- **Por que A1 foi reservado 2 vezes no teste de concorrência?** Uma vez em cada instância: cada processo tem sua memória. O `synchronized` só vale entre threads do mesmo processo.
- **Depois de um `DEADLINE_EXCEEDED`, a reserva aconteceu?** O servidor continua processando depois que o cliente desiste. No modo lento, ele confere se o cliente cancelou antes de gravar e, nesse caso, não grava (log `DESISTIU A1`). Fora desse ponto, o deadline protege o cliente, mas não desfaz a operação.
- **E se o Redis cair?** O servidor responde `UNAVAILABLE` e não vende pelo estado local: falhar fechado, para não reabrir a venda dupla.
- **E se um servidor cair sem avisar?** Ele continua na lista do Serviço de Nomes (não há heartbeat), mas o Health Check falha com `UNAVAILABLE` e o cliente o pula.
- **Instância nova depois que o cliente abriu?** Opção `2` (atualizar lista) busca de novo no Serviço de Nomes e recria os canais.

## 5. Situação do que falta

- Bônus Redis: script Lua e falhar fechado implementados e testados; D10 executada de novo em 04/12.
- Interface Swing e D12: testadas em Linux (ver `docs/status.md`, inclusive o que não foi testado). Falta ensaiar no PC Windows (WSL2) e enviar ao GitHub.
