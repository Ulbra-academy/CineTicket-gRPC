# Status: CineTicket gRPC

Situação em 27/11/2026. Status: **pronto para a apresentação parcial**. A demonstração completa e a entrega são em 04/12.

## Onde estamos

- Os 4 módulos de `docs/modulos.md` estão implementados com testes: 53 rodam e nenhum falha ou é pulado (com Redis no ar em `localhost:6379`).
- O sistema foi executado com processos reais em 27/11. Em 27/11 (Linux, `scripts/demo-linux.sh`) funcionaram todas as demonstrações D1 a D11 de `docs/requisitos.md`, incluindo a D10 (Redis: o mesmo assento reservado uma só vez no cluster).
- Há scripts de demonstração em `scripts/`, o README com as instruções de execução, os diagramas (`docs/diagramas.md` e `docs/diagramas.html`) e o roteiro da apresentação (`docs/apresentacao.md`).

## Pendências

| # | Pendência | Responsável | Desde |
|---|---|---|---|
| 1 | ~~Redis indisponível~~ Resolvido em 27/11: container `cineticket-redis` (`docker run -d --name cineticket-redis -p 6379:6379 --memory 128m redis:7`); testes de Redis e D10 passaram | Danilo Fernandes | 27/11/2026 |
| 2 | ~~`CinemaServer.encerrar()` não fechava o Redis~~ Resolvido em 27/11: `SeatRepository.fechar()` (padrão vazio) é chamado ao encerrar | Danilo Fernandes | 27/11/2026 |
| 3 | ~~`CinemaClient` com 163 linhas~~ Resolvido em 27/11: menu movido para `ClientMenu`; `CinemaClient` tem 121 linhas | Danilo Fernandes | 27/11/2026 |
| 4 | ~~Sem teste de `UNAVAILABLE`~~ Resolvido em 27/11: `servidorSaudavelMasIndisponivelViraMensagemUnavailable` (o `ServidorFalso` ganhou o campo `erro`) | Danilo Fernandes | 27/11/2026 |
| 5 | `ConcurrencyTester.tentarReservar` repete a chamada de reserva do `CinemaClient` | Danilo Fernandes | 27/11/2026 |
| 6 | O servidor falso dos testes do cliente (`ServidorFalso`) não confere se o assento existe. Foi por isso que o defeito do `Z1` passou despercebido | Danilo Fernandes | 27/11/2026 |
| 7 | Os diagramas não foram conferidos visualmente; abrir `docs/diagramas-explicados.html` e corrigir o que não desenhar. Gerar PNG automaticamente (mermaid-cli com Chrome) foi bloqueado pelo modo automático | Danilo Fernandes | 27/11/2026 |
| 8 | Repositório criado em `Ulbra-academy/CineTicket-gRPC` e código enviado em 27/11. Falta só a entrega final até 04/12 | Danilo Fernandes | 27/11/2026 |
| 9 | Um servidor que cai sem avisar continua na lista do Serviço de Nomes, porque não há heartbeat. O Health Check cobre esse caso; avaliar se vale mencionar ou melhorar | Danilo Fernandes | 27/11/2026 |

## Próximo passo

- Hoje: apresentar seguindo `docs/apresentacao.md`.
- Até 04/12: resolver o Redis (pendência 1) e rodar a demonstração D10. Depois, os ajustes das pendências 2 a 6 e a entrega no GitHub.

## Últimas entregas

As 3 mais recentes ficam aqui. As anteriores vão para `legado/status_completo_<dd-mm-aaaa>.md`.

- 27/11/2026: pendências 2, 3 e 4 resolvidas (fechar do Redis, `ClientMenu`, teste de `UNAVAILABLE`); 53 testes passando.
- 27/11/2026: Redis em Docker, testes 52/52 e demonstrações D1 a D11 em Linux; repositório no GitHub.
- 27/11/2026: execução real das demonstrações, scripts `.bat`, README, diagramas e roteiro de apresentação. Corrigido o teste de concorrência, que usava assentos inexistentes (`Z1`, `T1..Tn`).
- 27/11/2026: 4 módulos implementados com testes (Maven Wrapper, `.proto`, nameservice, server, client e extras).
- 27/11/2026: requisitos do projeto (`docs/requisitos.md`).
