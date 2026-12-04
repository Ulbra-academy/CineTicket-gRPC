# Decisões vigentes: CineTicket gRPC

Situação em 04/12/2026.

Cada decisão tem uma seção com título descritivo, para o `ctx procurar` achar. Decisão substituída vai para `legado/decisoes_substituidas.md`, com a data e o motivo da troca.

## Stack e arquitetura iniciais
- **Decisão:** Java 17+, Maven, `grpc-java` + `grpc-services` (health); balanceamento manual round-robin no cliente (sem o `round_robin` nativo do gRPC); concorrência com `synchronized` por instância; Redis opcional para estado global (bônus).
- **Por quê:** detalhes na seção "Decisões de projeto" de `CineTicket-gRPC-documentacao.md`.
- **Data e quem decidiu:** 27/11/2026, Danilo Fernandes.

## Escopo: tudo do enunciado, com os extras
- **Decisão:** implementar todos os requisitos do enunciado, o bônus Redis (estado entre instâncias) e o cliente com balanceamento automático do gRPC como extra, sem substituir o manual. Detalhes em `docs/requisitos.md`.
- **Por quê:** nota máxima, incluindo o +1,0 do bônus.
- **Data e quem decidiu:** 27/11/2026, Danilo Fernandes.

## Código simples e arquitetura clara
- **Decisão:** Java clássico (sem streams/lambdas complexas nem frameworks), uma classe por responsabilidade, classes e métodos curtos, regiões críticas pequenas e comentadas, logs que mostram a instância. Princípios P1–P7 em `docs/requisitos.md`.
- **Por quê:** o código será apresentado e cobrado na prova individual de 11/12.
- **Data e quem decidiu:** 27/11/2026, Danilo Fernandes.

## Ambiente de build e Redis
- **Decisão:** Maven Wrapper (`mvnw`) com o JDK 21 já existente em `%USERPROFILE%	ools`; Redis em Docker só para o bônus.
- **Por quê:** Maven não está instalado e Java não está no PATH; o wrapper roda igual em qualquer máquina da apresentação.
- **Data e quem decidiu:** 27/11/2026, proposta do Claude (confirmar).

## Interface gráfica em Swing (pacote `cineticket.ui`)
- **Decisão:** interface desktop em Swing, no pacote `cineticket.ui`, sem dependência nova. Ela sobe o Serviço de Nomes e os servidores como **processos filhos** (`ProcessBuilder` com o mesmo `java` e classpath), manda os comandos do console (`off`, `on`, `lento`, `normal`, `sair`) pelo stdin e mostra a saída num painel de log. Toda chamada gRPC roda em `SwingWorker`. Abre com `scripts/5-interface.bat` ou `scripts/interface-linux.sh`. Os `.bat` e o cliente de console continuam valendo.
- **Por quê:** Swing já vem no JDK (P7, poucas dependências) e processos filhos mantêm o sistema distribuído de verdade (cada servidor em sua JVM), então a venda dupla do modo local aparece igual à da demonstração com terminais. `SwingWorker` evita travar a tela durante deadlines de 2 s.
- **Alternativas descartadas:** JavaFX (precisa de dependência e módulos à parte no JDK 21); interface web (servidor HTTP e front-end a mais, fora do escopo); servidores como threads dentro da interface (compartilhariam a JVM e esconderiam o problema entre processos).
- **Data e quem decidiu:** 04/12/2026, plano aprovado pelo Danilo Fernandes.

## Reserva no Redis com script Lua, sem TTL em venda confirmada
- **Decisão:** `RedisSeatRepository.reservar` executa um script Lua: `SET assento:<sessao>:<id> <cliente> NX` e, se gravou, `INCR reservas:total`, numa operação só. Venda confirmada não tem TTL. Não existe RPC de cancelamento; se um dia existir, deve ser um Lua de comparar-e-apagar (apaga só se o dono for o mesmo cliente).
- **Por quê:** o Redis executa um script inteiro sem intercalar outros comandos, então a zona crítica (verificar, gravar e contar) fica atômica para todas as instâncias. Com dois comandos separados, uma queda entre o `SET` e o `INCR` deixava o contador menor que o número de vendas.
- **Alternativas descartadas:** `SET NX` + `INCR` separados (o modo anterior); `MULTI/EXEC` (não permite condicionar o `INCR` ao resultado do `SET`); lock distribuído (`SET lock NX PX` + Redlock), mais complexo e sem ganho aqui; TTL na venda (o assento vendido voltaria a ficar livre sozinho).
- **Data e quem decidiu:** 04/12/2026, plano aprovado pelo Danilo Fernandes.

## Estado central fora do ar: falhar fechado
- **Decisão:** no modo `--redis`, se o Redis não responder, `CinemaServiceImpl.reservarAssento` devolve `UNAVAILABLE` ("estado central indisponível"). O servidor **nunca** cai para o estado local. O cliente já trata `UNAVAILABLE` com mensagem.
- **Por quê:** cair para a memória local reabriria a venda dupla entre instâncias justamente quando ninguém está olhando. Recusar a venda é recuperável; vender o mesmo assento duas vezes não é. Antes, a exceção do Jedis virava `UNKNOWN`, sem explicação para o cliente.
- **Alternativas descartadas:** fallback para `LocalSeatRepository` (venda dupla); deixar a exceção escapar (`UNKNOWN`).
- **Data e quem decidiu:** 04/12/2026, plano aprovado pelo Danilo Fernandes.

## Reserva abandonada por deadline não é gravada
- **Decisão:** no modo lento, depois da espera de 3 s e antes de gravar, o servidor confere `Context.current().isCancelled()`. Se o cliente já desistiu (deadline de 2 s), responde `CANCELLED`, loga `[porta] DESISTIU A1 (deadline do cliente)` e não grava.
- **Por quê:** antes, o cliente recebia `DEADLINE_EXCEEDED` e o assento ficava reservado mesmo assim (reserva fantasma, que o cliente acha que falhou). A verificação fica logo antes da zona crítica.
- **Alternativas descartadas:** gravar e desfazer depois (precisaria de cancelamento, que não existe); aumentar o deadline (esconde o problema e quebra a D7); `Context.withCancellation`/listener assíncrono (mais código para o mesmo efeito na demonstração).
- **Limite:** cobre a espera do modo lento; se o cliente desistir durante a própria gravação, a reserva ainda pode valer.
- **Data e quem decidiu:** 04/12/2026, plano aprovado pelo Danilo Fernandes.

## Interface: tema escuro com Nimbus e log filtrado
- **Decisão:** tema escuro aplicado no Nimbus do JDK pelo `UIManager` (classe `Tema`), sem FlatLaf nem outra dependência. Barras de controles divididas em linhas curtas empilhadas e janela com mínimo de 1200x800. O painel de log esconde as linhas `LISTOU assentos` e as `pulado:` repetidas em menos de 5 s (`FiltroLog`, sem Swing e testado); a caixa "mostrar leituras e repetições" desliga o filtro. Os botões dos assentos usam `BasicButtonUI` para o verde/vermelho aparecer sólido.
- **Por quê:** com um `FlowLayout` numa linha só, os últimos botões ("Disparar", "Adicionar", "Atualizar lista") ficavam fora do painel; o refresh de 3 s enchia o log de `LISTOU` e escondia reservas e erros. Nimbus já vem no JDK (P7).
- **Alternativas descartadas:** FlatLaf (dependência nova); `WrapLayout` próprio (mais código do que dividir as barras); tirar o log `LISTOU` do servidor (ele é útil nos terminais da demonstração).
- **Data e quem decidiu:** 04/12/2026, pedido do Danilo Fernandes.

## Windows: WSL2 como caminho recomendado
- **Decisão:** no PC Windows, rodar pelo WSL2 (Ubuntu) com o projeto clonado em `~`, JDK 21 do apt ou SDKMAN e Redis no Docker Desktop ou no apt; interface pelo WSLg (Windows 11) ou VcXsrv (Windows 10). Guia em `docs/windows-wsl.md`. Os `.bat` nativos continuam como alternativa.
- **Por quê:** os scripts `.sh` (demonstração e interface) e o `./mvnw` rodam igual ao Linux, onde tudo foi testado.
- **Data e quem decidiu:** 04/12/2026, pedido do Danilo Fernandes. Passos próprios do Windows ainda não validados em Windows real.
