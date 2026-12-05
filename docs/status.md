# Status: CineTicket gRPC

Situação em 04/12/2026. Status: **PRONTO PARA ENTREGA**. A entrega é em 04/12.

## Onde estamos

- Os 5 módulos de `docs/modulos.md` estão implementados com testes. `./mvnw -B test` em 04/12 (Linux, Redis no ar): **75 testes, 0 falhas, 1 pulado**. O pulado é o `InterfaceIntegracaoTest`, que só roda com `-Dinterface.integracao=true` (precisa de tela e Redis); rodado à parte, passou (1/1, 43 s).
- Implementados e testados: Redis com script Lua (`SET NX` + `INCR` juntos), `UNAVAILABLE` com Redis fora do ar (falhar fechado), reserva abandonada por deadline não gravada (`DESISTIU`), `ResultadoReserva`/`VerificadorDeVendas`/`reservarDetalhado`, veredito na opção `6` do menu, `ClusterConcorrenciaTest`.
- `scripts/demo-linux.sh` executado de novo em 04/12 (Linux): D1–D11 funcionaram. D8/D9 em modo local: A1 vendido 2x e veredito `VENDA DUPLA`; D10 com `--redis`: 1 venda em 50 threads.
- **Modo local vende uma vez por instância, por design (D9).** O `synchronized` só vale dentro de uma JVM. Para o cluster, use `--redis`.
- **Interface Swing (EX3)** revisada em 04/12: tema escuro (Nimbus do JDK, sem dependência nova), barras de controles em várias linhas (antes, "Disparar", "Adicionar", "Atualizar lista" e "Atualizar" ficavam cortados), janela com mínimo de 1200x800, log sem as linhas `LISTOU` do refresh periódico nem `pulado:` repetido (`FiltroLog`), sem prefixo duplicado (`[50051] [50051]`).
- **O que foi testado na interface (04/12, Linux/Wayland, DISPLAY :0):** o `InterfaceIntegracaoTest` abre a janela real, sobe processos reais (nomes, 50051, 50052, 50053) e aciona os botões com `doClick()` na EDT. Passou em: modo Redis com `Disparar` → 1 venda e veredito `OK`; `6 seguidas` alternando 50051/50052; visão fixa da 50052; `Reservar selecionado` (E8); `off`/`on` (NOT_SERVING e pulado); `lento`/`normal` (`DEADLINE_EXCEEDED` e `DESISTIU`); troca para modo Local e `Disparar` → 2 vendas de servidores diferentes e `VENDA DUPLA`; `sair` + `Adicionar` 50052; `Adicionar` 50053; `Atualizar lista`; `Derrubar` 50053 (pulado `UNAVAILABLE`); nenhum botão cortado a 1200x800; nenhum `LISTOU` no log; fechar a janela (WINDOW_CLOSING) encerra todos os processos filhos e libera as portas 50050–50053. Capturas da janela (PNG) conferidas visualmente.
- **O que não foi testado na interface:** cliques com o mouse de verdade (sem xdotool/Robot utilizável no Wayland; os botões foram acionados por `doClick`, que roda o mesmo código); captura da tela inteira (o `import` falhou no Wayland); a interface aberta por `scripts/interface-linux.sh --redis` subiu o cluster e foi encerrada por SIGTERM (shutdown hook: nada sobrou), não pelo botão de fechar. **Nada foi executado em Windows** (nem `.bat`, nem WSL).
- **Rodado em Windows 11 + WSL2 (Ubuntu-22.04) em 04/12:** JDK 21 instalado em `~/tools/jdk-21.0.13.1+2` (sem root), Redis pelo `apt` (`service redis-server start`), clone em `~/CineTicket-gRPC`; `./mvnw -B test`, `scripts/demo-linux.sh` (D1–D11 com Redis) e `scripts/interface-linux.sh --redis` (WSLg) funcionaram. Os `.bat` nativos continuam sem teste.
- **Ajustes da interface depois disso (04/12):** botões, cabeçalhos de tabela e combos agora são escuros com texto branco (antes: cinza com texto claro, sem contraste); botão `Reiniciar` no `PainelCluster` (sobe de novo o servidor selecionado quando o processo está parado); botão `Limpar resultados` no `PainelConcorrencia`; diagramas 7 e 9 cobrem o pacote `ui`. Os assentos usam `Apoio.botaoSimples` (sem hover) para manter o verde/vermelho. Conferido por captura de tela da janela; o hover e o clique do mouse não foram exercitados.
- Windows: o caminho recomendado é o WSL2, documentado em `docs/windows-wsl.md` (JDK 21, Redis via Docker Desktop ou apt, clone em `~`, WSLg/VcXsrv); os passos próprios do Windows estão marcados como não validados.
- Antes de testar ou demonstrar o Redis: `docker start cineticket-redis` (Docker) ou `sudo service redis-server start` (apt no WSL). Para zerar os dados do projeto sem apagar o resto do Redis: apagar as chaves `assento:*` e `reservas:total`.

## Defeitos e limites conhecidos

- No modo Redis, a `sessao-1` da grade de assentos fica gravada entre execuções (assentos continuam vermelhos). Para começar limpo: `docker exec cineticket-redis redis-cli FLUSHALL`. O painel Concorrência usa sessão nova a cada disparo e não é afetado.
- "Aplicar modo" reinicia todas as portas da tabela, inclusive um servidor derrubado ou encerrado com `sair` (ele volta a rodar).
- O filtro vale só para o painel de log; o terminal que abriu a interface continua recebendo todas as linhas, inclusive `LISTOU`.
- No tamanho mínimo, a tabela de chamadas do painel Concorrência mostra poucas linhas de cada vez (tem rolagem).
- `demo-linux.sh`: o título da fase D8 diz "só 1 vence", mas no modo local o resultado esperado e obtido é 2 (um por instância).

## Pendências

| # | Pendência | Responsável | Desde |
|---|---|---|---|
| 7 | Os diagramas (agora com o `ui` e o diagrama 9) não foram conferidos visualmente; abrir `docs/diagramas-explicados.html` e corrigir o que não desenhar (inclui o diagrama 8). Gerar PNG automaticamente (mermaid-cli com Chrome) foi bloqueado pelo modo automático | Danilo Fernandes | 27/11/2026 |
| 8 | Repositório em `Ulbra-academy/CineTicket-gRPC`. Rodada de 04/12 (ajustes da interface e docs) commitada pelo fluxo de 04/12; conferir no GitHub se o push entrou | Danilo Fernandes | 27/11/2026 |
| 9 | Um servidor que cai sem avisar continua na lista do Serviço de Nomes, porque não há heartbeat. O Health Check cobre esse caso; avaliar se vale mencionar ou melhorar | Danilo Fernandes | 27/11/2026 |
| 10 | Validar no PC Windows: WSL2 pelo `docs/windows-wsl.md` (testes, `demo-linux.sh`, interface com WSLg) e, se for usar, os `.bat` nativos com a interface nova | Danilo Fernandes | 04/12/2026 |

Pendências 1 a 4 resolvidas em 27/11; 5 e 6 resolvidas em 04/12 (`ConcurrencyTester` usa `reservarDetalhado` e guarda os resultados; `ServidorFalso` valida o assento e lê `size()` dentro do lock).

## Próximo passo

- No PC Windows: seguir `docs/windows-wsl.md`, rodar `./mvnw -B test` e a interface; depois commitar e enviar ao GitHub (pendência 8).

## Últimas entregas

As 3 mais recentes ficam aqui. As anteriores vão para `legado/status_completo_<dd-mm-aaaa>.md`.

- 04/12/2026 (WSL2): instalação e execução no Windows via WSL2; interface com botões legíveis, `Reiniciar` e `Limpar resultados`; diagramas atualizados com o pacote `ui`.
- 04/12/2026: interface Swing (tema escuro, controles sem corte, log filtrado) testada com processos reais pelo `InterfaceIntegracaoTest`; correção da venda dupla e ajustes do Redis implementados; guia `docs/windows-wsl.md`; 75 testes, 0 falhas, 1 pulado; D1–D11 de novo em Linux.
- 27/11/2026: pendências 2, 3 e 4 resolvidas (fechar do Redis, `ClientMenu`, teste de `UNAVAILABLE`); 53 testes passando.
- 27/11/2026: Redis em Docker, testes 52/52 e demonstrações D1 a D11 em Linux; repositório no GitHub.
