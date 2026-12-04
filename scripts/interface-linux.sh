#!/bin/bash
# Interface Swing do CineTicket (Linux). Requer: target/classes e target/classpath.txt
# (rodar antes: ./mvnw -q -B compile dependency:build-classpath -Dmdep.outputFile=target/classpath.txt).
# Uso: scripts/interface-linux.sh [--redis localhost:6379]
if [ -d "$HOME/tools/jdk-21.0.13.1+2" ]; then
  export JAVA_HOME=$HOME/tools/jdk-21.0.13.1+2 PATH=$HOME/tools/jdk-21.0.13.1+2/bin:$PATH
fi
cd "$(dirname "$0")/.." || exit 1
exec java -Dstdout.encoding=UTF-8 -cp "target/classes:$(cat target/classpath.txt)" cineticket.ui.CineTicketApp "$@"
