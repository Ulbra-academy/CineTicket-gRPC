# Decisões vigentes: CineTicket gRPC

Situação em 27/11/2026.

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
