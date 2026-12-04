#!/bin/bash
# Demonstrações D1-D11 com processos reais (Linux/WSL). Requer: JDK 21 (em ~/tools ou no PATH), target/classpath.txt (mvnw dependency:build-classpath -Dmdep.outputFile=target/classpath.txt) e Redis em localhost:6379 (container cineticket-redis ou redis-server do apt).
# Uso: scripts/demo-linux.sh <pasta-do-projeto>
if [ -d "$HOME/tools/jdk-21.0.13.1+2" ]; then
  export JAVA_HOME=$HOME/tools/jdk-21.0.13.1+2 PATH=$HOME/tools/jdk-21.0.13.1+2/bin:$PATH
fi
cd "$1" || exit 1
L=$(mktemp -d); CP="target/classes:$(cat target/classpath.txt)"
J="java -Xmx64m -Dstdout.encoding=UTF-8 -cp $CP"
PIDS=()
mem(){ echo "   [RAM disponível: $(free -m | awk '/Mem:/{print $7}') MB]"; }
fase(){ echo; echo "=== $1 ==="; mem; }
fifo(){ mkfifo $L/$1; }
start_srv(){ # nome porta [extra]
  fifo $1; exec {fd}<>$L/$1; eval "FD_$1=$fd"
  $J cineticket.server.CinemaServer $2 $3 $4 <$L/$1 >$L/$1.log 2>&1 & PIDS+=($!); eval "PID_$1=$!"; }
say(){ local v="FD_$1"; echo "$2" >&${!v}; }
start_cli(){ fifo cli; exec {fdc}<>$L/cli; $J cineticket.client.CinemaClient localhost:50050 <$L/cli >$L/cli.log 2>&1 & CPID=$!; PIDS+=($!); }
cli(){ for l in "$@"; do echo "$l" >&$fdc; sleep 0.4; done; sleep 2.5; }
mark(){ wc -l < $L/cli.log; }
show(){ tail -n +$(($1+1)) $L/cli.log | grep -vE "^$|^1 listar"; }
stop_all(){ for p in "${PIDS[@]}"; do kill $p 2>/dev/null; done; wait 2>/dev/null; PIDS=(); }
trap 'stop_all; rm -rf $L' EXIT

fase "D1 - Serviço de Nomes + 2 instâncias: registro"
fifo nomes; exec {fdn}<>$L/nomes; $J cineticket.nameservice.NameServiceServer <$L/nomes >$L/nomes.log 2>&1 & PIDS+=($!)
sleep 2; start_srv s1 50051; start_srv s2 50052; sleep 3
grep -h "registrada" $L/nomes.log

fase "D2 - Cliente mostra lista do Serviço de Nomes"
start_cli; sleep 3; show 0

fase "D3 - 6 requisições alternando entre as instâncias"
m=$(mark); cli 5 6; show $m

fase "D8 - 50 threads: mesmo assento (só 1 vence) e assentos diferentes"
m=$(mark); cli 6 50; show $m

fase "D9 - Modo local: mesmo assento C3 reservado em cada instância"
m=$(mark); cli 3 C3 ana 3 C3 bia; show $m

fase "D7 - Modo lento -> DEADLINE_EXCEEDED"
say s1 lento; say s2 lento; sleep 1
m=$(mark); cli 3 D1 carla; show $m
say s1 normal; say s2 normal; sleep 1

fase "D4 - 'off' na instância 1: cliente pula; 'on': volta ao rodízio"
say s1 off; sleep 1; m=$(mark); cli 5 4; show $m
echo "-- on --"; say s1 on; sleep 1; m=$(mark); cli 5 4; show $m

fase "D5 - Encerrar instância 2: cliente segue com a 1"
say s2 sair; sleep 3; m=$(mark); cli 5 4; show $m
grep -h "removida" $L/nomes.log

fase "D6 - Todas fora: 'nenhum servidor saudável'"
say s1 off; sleep 1; m=$(mark); cli 5 2; show $m
cli 0; stop_all

fase "D10 - Modo --redis: mesmo assento só 1 vez no cluster"
docker exec cineticket-redis redis-cli FLUSHALL >/dev/null 2>&1 || redis-cli FLUSHALL >/dev/null
fifo nomes2; exec {fdn}<>$L/nomes2; $J cineticket.nameservice.NameServiceServer <$L/nomes2 >$L/nomes2.log 2>&1 & PIDS+=($!)
sleep 2; start_srv r1 50051 --redis localhost:6379; start_srv r2 50052 --redis localhost:6379; sleep 3
rm -f $L/cli; start_cli; sleep 3; m=$(mark); cli 3 C3 ana 3 C3 bia; show $m
m=$(mark); cli 6 50; show $m
cli 0; stop_all

fase "D11 - Cliente automático do gRPC (round_robin)"
fifo nomes3; exec {fdn}<>$L/nomes3; $J cineticket.nameservice.NameServiceServer <$L/nomes3 >$L/nomes3.log 2>&1 & PIDS+=($!)
sleep 2; start_srv t1 50051; start_srv t2 50052; sleep 3
$J cineticket.client.AutoBalancedClient localhost:50050 6 2>&1 | tail -12
fase "fim"
