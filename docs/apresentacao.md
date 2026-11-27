# Roteiro de apresentação: CineTicket gRPC

Situação em 27/11/2026. Apresentação parcial de 27/11: mostrar o projeto em andamento, **o que já está pronto e o que falta**.
Tudo abaixo foi executado com processos reais em 27/11/2026 e funcionou (exceto o Redis, ver "O que falta").

## Antes de começar (5 min antes)

1. `scripts\compilar.bat`
2. Abrir 4 terminais (de preferência lado a lado) e `docs\diagramas-explicados.html` no navegador.
3. Fechar instâncias antigas (Ctrl+C) para começar com a sala vazia: o estado fica na memória de cada servidor.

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
| D11 (extra) | Com 2 servidores no ar: `scripts\4-cliente-automatico.bat 6` | O mesmo resultado só com configuração do gRPC (`round_robin` + `healthCheckConfig`) |

## 3. Código para mostrar (abrir no editor)

| Ponto | Arquivo | O que destacar |
|---|---|---|
| Round-robin + health | `client/LoadBalancer.java` | Só `avancarIndice()` é `synchronized`; `Health.Check` com deadline fora do lock (igual ao exemplo do enunciado) |
| Região crítica do servidor | `server/LocalSeatRepository.java` | `reservar` `synchronized`: verificar-e-gravar é uma operação só |
| Deadline e falhas | `client/CinemaClient.java` (`reservar`, `descreverErro`) | `withDeadlineAfter(2, SECONDS)`; `DEADLINE_EXCEEDED` e `UNAVAILABLE` viram mensagem |
| Health no servidor | `server/CinemaServer.java`, `server/ServerConsole.java` | `HealthStatusManager`; comandos `off`/`on` |
| Registro | `server/NameServiceRegistrar.java`, `nameservice/ServerRegistry.java` | Registro ao subir, remoção ao sair; lista `synchronized` |
| Bônus | `server/RedisSeatRepository.java` | `SET ... NX`: por que `synchronized` não serve entre processos |

## 4. Pontos que o professor pode perguntar

- **Por que o `Health.Check` fica fora do `synchronized`?** É chamada de rede; dentro do lock, todas as requisições do cliente seriam atendidas uma de cada vez.
- **Por que A1 foi reservado 2 vezes no teste de concorrência?** Uma vez em cada instância: cada processo tem sua memória. O `synchronized` só vale entre threads do mesmo processo.
- **Depois de um `DEADLINE_EXCEEDED`, a reserva aconteceu?** Pode ter acontecido: o servidor continua processando depois que o cliente desiste (no log do servidor aparece a reserva). O deadline protege o cliente, não desfaz a operação.
- **E se um servidor cair sem avisar?** Ele continua na lista do Serviço de Nomes (não há heartbeat), mas o Health Check falha com `UNAVAILABLE` e o cliente o pula.
- **Instância nova depois que o cliente abriu?** Opção `2` (atualizar lista) busca de novo no Serviço de Nomes e recria os canais.

## 5. O que falta (dizer na apresentação de hoje)

- Bônus Redis: código e 4 testes prontos, **ainda não executados** (Docker desta máquina precisa do WSL2).
- Pequenos ajustes de código (ver `docs/status.md`), entrega no GitHub com o README (prazo 04/12).
